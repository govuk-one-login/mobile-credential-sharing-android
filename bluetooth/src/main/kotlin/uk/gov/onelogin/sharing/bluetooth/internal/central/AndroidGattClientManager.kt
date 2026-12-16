package uk.gov.onelogin.sharing.bluetooth.internal.central

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import androidx.annotation.RequiresPermission
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import uk.gov.logging.api.v3.Logger
import uk.gov.onelogin.sharing.bluetooth.api.central.GattClientError
import uk.gov.onelogin.sharing.bluetooth.api.central.GattClientEvent
import uk.gov.onelogin.sharing.bluetooth.api.central.GattClientManager
import uk.gov.onelogin.sharing.bluetooth.api.central.connector.BluetoothGattConnector
import uk.gov.onelogin.sharing.bluetooth.internal.core.BLE_SEND_NOTIFICATION_DELAY
import uk.gov.onelogin.sharing.bluetooth.internal.core.GattUuids.CLIENT_2_SERVER_UUID
import uk.gov.onelogin.sharing.bluetooth.internal.core.GattUuids.CLIENT_CHARACTERISTIC_CONFIG_UUID
import uk.gov.onelogin.sharing.bluetooth.internal.core.GattUuids.SERVER_2_CLIENT_UUID
import uk.gov.onelogin.sharing.bluetooth.internal.core.GattUuids.STATE_UUID
import uk.gov.onelogin.sharing.bluetooth.internal.core.GattWriter
import uk.gov.onelogin.sharing.bluetooth.internal.core.MessageReassembler
import uk.gov.onelogin.sharing.bluetooth.internal.core.MtuValues
import uk.gov.onelogin.sharing.bluetooth.internal.core.MtuValues.MIN_MTU
import uk.gov.onelogin.sharing.bluetooth.internal.core.SessionEndStates
import uk.gov.onelogin.sharing.bluetooth.internal.core.sendChunkedMessage
import uk.gov.onelogin.sharing.bluetooth.internal.peripheral.MdocState
import uk.gov.onelogin.sharing.bluetooth.internal.validator.ServiceValidator
import uk.gov.onelogin.sharing.bluetooth.internal.validator.ValidationResult
import uk.gov.onelogin.sharing.core.di.ApplicationScope
import uk.gov.onelogin.sharing.core.logger.LoggerException
import uk.gov.onelogin.sharing.core.logger.logTag
import uk.gov.onelogin.sharing.prerequisites.api.permissions.BluetoothPermissions.getBluetoothPermissions
import uk.gov.onelogin.sharing.prerequisites.api.permissions.PermissionChecker

const val INVALID_SERVICE = "Gatt Service does not have a state characteristic"

@ContributesBinding(AppScope::class)
@Suppress("TooManyFunctions", "LongParameterList")
class AndroidGattClientManager(
    private val permissionChecker: PermissionChecker,
    private val serviceValidator: ServiceValidator,
    private val gattWriter: GattWriter,
    private val logger: Logger,
    private val writeQueue: GattWriteQueue,
    @param:ApplicationScope private val coroutineScope: CoroutineScope,
    reassemblerFactory: MessageReassembler.Factory,
    maxReceiveBufferSize: Int = DEFAULT_MAX_RECEIVE_BUFFER_SIZE,
    private val connector: BluetoothGattConnector
) : GattClientManager {
    private val _events = MutableSharedFlow<GattClientEvent>(
        extraBufferCapacity = 32
    )
    override val events: SharedFlow<GattClientEvent> = _events

    @Volatile
    private var bluetoothGatt: BluetoothGatt? = null

    @Volatile
    private var serviceUuid: UUID? = null
    private val eventEmitter = GattClientEventEmitter {
        handleGattEvent(it)
    }

    @Volatile
    private var mtu = MIN_MTU

    @Volatile
    private var isSessionEnd = false

    @Volatile
    private var isTerminating = false

    /**
     * Guards the one-time emission of [GattClientEvent.ConnectionStateStarted]. Readiness is
     * deferred until the START write is confirmed so the following SessionEstablishment write is
     * not submitted while START is still in flight (which the stack can reject as busy).
     */
    private val startSignalled = AtomicBoolean(false)

    @Volatile
    private var startTimeoutJob: Job? = null

    @Volatile
    private var awaitingStartConfirmation = false

    /**
     * Set once services are discovered and notifications are subscribed. Some stacks (observed
     * Pixel to Pixel) complete an MTU exchange before service discovery, so an early
     * `onMtuChanged` must not start the setup sequence.
     */
    @Volatile
    private var servicesSubscribed = false

    /** Set once any `onMtuChanged` has been received for the current connection. */
    @Volatile
    private var mtuNegotiated = false

    /**
     * Fallback for a missing `onMtuChanged`. Some stacks and firmware never deliver the callback
     * even though the request succeeded, which would otherwise stall setup indefinitely.
     */
    @Volatile
    private var mtuTimeoutJob: Job? = null

    /** Guards the descriptor/START setup sequence so it only starts once per connection. */
    private val setupStarted = AtomicBoolean(false)
    private val pendingDescriptorWrites = ArrayDeque<BluetoothGattDescriptor>()
    private val reassembler: MessageReassembler =
        reassemblerFactory.create(maxReceiveBufferSize)

    override fun connect(device: BluetoothDevice, serviceUuid: UUID) {
        if (permissionChecker.checkPermissions(getBluetoothPermissions()).isNotEmpty()) {
            _events.tryEmit(
                GattClientEvent.Error(
                    GattClientError.BLUETOOTH_PERMISSION_MISSING
                )
            )
            return
        }

        this.serviceUuid = serviceUuid
        pendingDescriptorWrites.clear()
        reassembler.clear()
        servicesSubscribed = false
        mtuNegotiated = false
        mtu = MIN_MTU
        setupStarted.set(false)
        isTerminating = false
        isSessionEnd = false
        cancelStartConfirmation()
        cancelMtuTimeout()
        startSignalled.set(false)
        _events.tryEmit(GattClientEvent.Connecting)

        val callback: BluetoothGattCallback = GattClientCallback(eventEmitter, logger)
        val allowAutoConnection = false
        val transport = BluetoothDevice.TRANSPORT_LE
        bluetoothGatt = try {
            connector.connect(
                allowAutoConnection = allowAutoConnection,
                callback = callback,
                device = device,
                transport = transport
            )
        } catch (e: SecurityException) {
            logger.error(logTag, "Security exception", e)
            _events.tryEmit(
                GattClientEvent.Error(
                    GattClientError.BLUETOOTH_PERMISSION_MISSING
                )
            )
            null
        }

        if (bluetoothGatt == null) {
            _events.tryEmit(
                GattClientEvent.Error(
                    GattClientError.BLUETOOTH_GATT_NOT_AVAILABLE
                )
            )
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun disconnect() {
        logger.debug(logTag, "Disconnect GATT client")
        cancelStartConfirmation()
        cancelMtuTimeout()
        bluetoothGatt?.disconnect()
        bluetoothGatt?.close()
        bluetoothGatt = null
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun notifySessionEnd(): SessionEndStates {
        val gatt =
            bluetoothGatt ?: return SessionEndStates.WRITE_TO_SERVER_FAILED

        val state = gatt
            .getService(serviceUuid)
            ?.getCharacteristic(STATE_UUID) ?: return handleError(
            GattClientError.INVALID_SERVICE,
            INVALID_SERVICE
        ).let { SessionEndStates.WRITE_TO_SERVER_FAILED }

        val endVal = byteArrayOf(MdocState.END.code)

        val writeSuccess = gattWriter.writeCharacteristic(
            gatt = gatt,
            characteristic = state,
            value = endVal
        )

        if (!writeSuccess) return SessionEndStates.WRITE_TO_SERVER_FAILED

        logger.debug(logTag, "GATT: Wrote 0x02 to State characteristic")
        logger.debug(
            logTag,
            "BLE session terminated successfully via GATT End command"
        )
        isSessionEnd = true

        return SessionEndStates.SUCCESS
    }

    private fun handleGattEvent(event: GattEvent) {
        try {
            when (event) {
                is GattEvent.ConnectionStateChange -> connectionChanged(event)
                is GattEvent.ServicesDiscovered -> servicesDiscovered(event)
                is GattEvent.MtuChange -> changedMtu(event)
                is GattEvent.CharacteristicWrite -> characteristicWritten(event)
                is GattEvent.CharacteristicChanged -> handleCharacteristicChanged(event)
                is GattEvent.DescriptorWrite -> descriptorWritten(event)
                is GattEvent.ServiceChanged -> handleServiceChanged()
            }
        } catch (e: SecurityException) {
            logger.error(logTag, "Security exception", e)
            _events.tryEmit(
                GattClientEvent.Error(GattClientError.BLUETOOTH_PERMISSION_MISSING)
            )
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override suspend fun sendMessage(data: ByteArray): Boolean {
        val gatt = bluetoothGatt ?: return false
        val uuid = serviceUuid ?: return false
        val characteristic = gatt.getService(uuid)
            ?.getCharacteristic(CLIENT_2_SERVER_UUID) ?: return false

        return sendChunkedMessage(data, mtu, logger) { chunk ->
            val written = gattWriter.writeCharacteristic(
                gatt = gatt,
                characteristic = characteristic,
                value = chunk
            )
            written && writeQueue.awaitWriteConfirmation()
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun connectionChanged(event: GattEvent.ConnectionStateChange) {
        val address = event.gatt.device.address

        val clientEvent = when {
            event.status == BluetoothGatt.GATT_SUCCESS &&
                event.newState == BluetoothGatt.STATE_CONNECTED -> {
                bluetoothGatt = event.gatt

                bluetoothGatt?.discoverServices()

                GattClientEvent.Connected(address)
            }

            event.newState == BluetoothGatt.STATE_DISCONNECTED -> {
                cancelStartConfirmation()
                cancelMtuTimeout()
                bluetoothGatt?.close()
                bluetoothGatt = null
                GattClientEvent.Disconnected(address, isSessionEnd)
            }

            else -> GattClientEvent.UnsupportedEvent(
                address,
                event.status,
                event.newState
            )
        }

        _events.tryEmit(clientEvent)
    }

    /**
     * Begins the GATT connection setup sequence:
     * 1. [servicesDiscovered] enables notifications and queues CCCD descriptor writes.
     * 2. [changedMtu] triggers [writeNextDescriptor] to drain the queue.
     * 3. [descriptorWritten] chains through remaining descriptors; once all are
     *    written it calls [writeStartState] to signal the session is ready.
     */
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun servicesDiscovered(event: GattEvent.ServicesDiscovered) {
        logger.debug(logTag, "Services discovered: status=${event.status}")

        if (event.status != BluetoothGatt.GATT_SUCCESS) {
            _events.tryEmit(
                GattClientEvent.Error(
                    GattClientError.SERVICE_DISCOVERED_ERROR
                )
            )
            return
        }

        val service = event.gatt.getService(serviceUuid)
        if (service == null) {
            _events.tryEmit(
                GattClientEvent.Error(
                    GattClientError.SERVICE_NOT_FOUND
                )
            )
            return
        }

        if (serviceValidator.validate(service) is ValidationResult.Failure) {
            logger.debug(logTag, "Incompatible mDL service: missing characteristics")
            _events.tryEmit(
                GattClientEvent.Error(
                    GattClientError.INVALID_SERVICE
                )
            )
        } else {
            subscribeToCharacteristics(service)
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun subscribeToCharacteristics(service: BluetoothGattService) {
        val gatt = bluetoothGatt.let { bluetoothGatt } ?: return

        val state = service.getCharacteristic(STATE_UUID)
        val serverToClient = service.getCharacteristic(SERVER_2_CLIENT_UUID)

        if (state == null || serverToClient == null) {
            handleError(GattClientError.INVALID_SERVICE, INVALID_SERVICE)
            return
        }

        // Enable local notification listeners
        val success = gatt.setCharacteristicNotification(
            state,
            true
        ) && gatt.setCharacteristicNotification(serverToClient, true)

        if (!success) {
            handleError(
                GattClientError.FAILED_TO_SUBSCRIBE,
                "Failed to subscribe to characteristics"
            )
            return
        }

        logger.debug(logTag, "Notifications enabled, checking CCCD descriptors")

        // Queue CCCD descriptor writes for after MTU negotiation completes.
        // setCharacteristicNotification only registers a local listener on Android.
        // The explicit CCCD write tells the remote peripheral to send notifications.
        // This is required for iOS interoperability — CoreBluetooth peripherals will
        // not emit notifications unless the CCCD descriptor has been written. Testing
        // with Android-only devices may mask this requirement.
        listOf(state, serverToClient).forEach { characteristic ->
            characteristic
                .getDescriptor(CLIENT_CHARACTERISTIC_CONFIG_UUID)
                ?.let { pendingDescriptorWrites.addLast(it) }
        }
        servicesSubscribed = true
        requestMtuOrStartSetup(gatt)
    }

    /**
     * Requests the maximum MTU; setup continues from the resulting `onMtuChanged`. If the MTU was
     * already exchanged before discovery (another request may not call back) or the request
     * cannot be made, setup starts immediately instead.
     */
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun requestMtuOrStartSetup(gatt: BluetoothGatt) {
        if (mtuNegotiated) {
            logger.debug(logTag, "MTU already negotiated ($mtu), starting setup")
            startSetup(gatt)
            return
        }

        val mtuRequestSuccess = gatt.requestMtu(MtuValues.MAX_MTU)
        logger.debug(logTag, "Request max MTU success: $mtuRequestSuccess")
        if (!mtuRequestSuccess) {
            startSetup(gatt)
            return
        }

        mtuTimeoutJob?.cancel()
        mtuTimeoutJob = coroutineScope.launch {
            delay(MTU_CALLBACK_TIMEOUT.milliseconds)
            if (!mtuNegotiated) {
                logger.debug(
                    logTag,
                    "onMtuChanged not received within ${MTU_CALLBACK_TIMEOUT}ms; " +
                        "continuing setup with default MTU ($mtu)"
                )
                startSetup(gatt)
            }
        }
    }

    private fun cancelMtuTimeout() {
        mtuTimeoutJob?.cancel()
        mtuTimeoutJob = null
    }

    @Suppress("DEPRECATION")
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun writeNextDescriptor(gatt: BluetoothGatt) {
        val descriptor = pendingDescriptorWrites.removeFirstOrNull() ?: return

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(
                descriptor,
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            )
        } else {
            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            gatt.writeDescriptor(descriptor)
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun descriptorWritten(event: GattEvent.DescriptorWrite) {
        if (event.status != BluetoothGatt.GATT_SUCCESS) {
            return handleError(
                GattClientError.FAILED_TO_SUBSCRIBE,
                "Failed to write CCCD descriptor: status=${event.status}"
            )
        }
        logger.debug(logTag, "CCCD descriptor written for: ${event.descriptor.characteristic.uuid}")
        if (pendingDescriptorWrites.isNotEmpty()) {
            writeNextDescriptor(event.gatt)
        } else {
            logger.debug(logTag, "All CCCD descriptors written")
            writeStartState()
        }
    }

    @Suppress("DEPRECATION")
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun changedMtu(event: GattEvent.MtuChange) {
        logger.debug(logTag, "MTU negotiated: ${event.mtu}")
        mtu = event.mtu
        mtuNegotiated = true
        cancelMtuTimeout()

        if (!servicesSubscribed) {
            logger.debug(logTag, "MTU negotiated before service discovery; deferring setup")
            return
        }
        startSetup(event.gatt)
    }

    /**
     * Starts the CCCD descriptor writes followed by the START write. Runs at most once per
     * connection so duplicate `onMtuChanged` callbacks cannot restart it mid-flight.
     */
    @Suppress("DEPRECATION")
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun startSetup(gatt: BluetoothGatt) {
        if (!setupStarted.compareAndSet(false, true)) return

        if (pendingDescriptorWrites.isNotEmpty()) {
            writeNextDescriptor(gatt)
        } else {
            writeStartState()
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun writeStartState() {
        val gatt = bluetoothGatt ?: return
        val state = gatt
            .getService(serviceUuid)
            ?.getCharacteristic(STATE_UUID) ?: return handleError(
            GattClientError.INVALID_SERVICE,
            INVALID_SERVICE
        )

        val startValue = byteArrayOf(MdocState.START.code)
        awaitingStartConfirmation = true
        startSignalled.set(false)
        val writeSuccess = gattWriter.writeCharacteristic(
            gatt = gatt,
            characteristic = state,
            value = startValue
        )

        if (!writeSuccess) {
            awaitingStartConfirmation = false
            handleError(
                GattClientError.FAILED_TO_START,
                "Failed to write 'Start' state"
            )
            return
        }

        // Readiness is signalled once START is confirmed (see characteristicWritten); the
        // timeout fallback ensures setup proceeds if the confirmation never arrives.
        startTimeoutJob?.cancel()
        startTimeoutJob = coroutineScope.launch {
            delay(START_CONFIRMATION_TIMEOUT.milliseconds)
            if (awaitingStartConfirmation) {
                logger.debug(
                    logTag,
                    "START confirmation timed out; proceeding after fallback delay"
                )
                emitConnectionStarted()
            }
        }
    }

    private fun emitConnectionStarted() {
        cancelStartConfirmation()
        if (startSignalled.compareAndSet(false, true)) {
            logger.debug(logTag, "Connection state = STARTED")
            _events.tryEmit(GattClientEvent.ConnectionStateStarted)
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun characteristicWritten(event: GattEvent.CharacteristicWrite) {
        val uuid = event.characteristic.uuid
        val isPendingStart = awaitingStartConfirmation && uuid == STATE_UUID

        if (event.status != BluetoothGatt.GATT_SUCCESS) {
            if (isPendingStart) {
                cancelStartConfirmation()
            } else {
                writeQueue.onWriteComplete(uuid, false)
            }
            return handleError(
                GattClientError.FAILED_TO_START,
                "Failed to write 'Start' state"
            )
        }

        logger.debug(logTag, "Wrote value to characteristic: $uuid")

        // Signal readiness only after START is confirmed, pacing the SessionEstablishment write.
        if (isPendingStart) {
            emitConnectionStarted()
            return
        }

        writeQueue.onWriteComplete(uuid, true)
    }

    private fun cancelStartConfirmation() {
        awaitingStartConfirmation = false
        startTimeoutJob?.cancel()
        startTimeoutJob = null
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun handleServiceChanged() {
        // Some BLE stacks (observed on Android peripheral) emit a spurious Service Changed
        // indication as a side-effect of the holder closing its GATT server after receiving
        // the SessionEstablishment. Suppress it once the connection setup has completed or
        // when we are already tearing down, as it carries no actionable meaning at that point.
        if (isTerminating || startSignalled.get()) return
        handleError(
            GattClientError.SERVICE_CHANGED,
            "Remote GATT server services changed - session invalidated"
        )
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun handleError(error: GattClientError, reason: String) {
        logger.error(logTag, reason, LoggerException(reason))

        _events.tryEmit(
            GattClientEvent.Error(
                error
            )
        )

        disconnect()
    }

    /**
     * Handles incoming notification changes from the central device.
     */
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun handleCharacteristicChanged(event: GattEvent.CharacteristicChanged) {
        if (isTerminating) return
        val firstByte = event.value?.firstOrNull() ?: return

        when (event.characteristic.uuid) {
            STATE_UUID -> {
                when (firstByte) {
                    MdocState.END.code -> {
                        logger.debug(logTag, "GATT: Received notification 0x02 on State")
                        isSessionEnd = true
                        bluetoothGatt?.disconnect()

                        GattClientEvent.SessionEnd(SessionEndStates.SUCCESS)
                    }

                    else -> {
                        // Currently do nothing with codes other than [END].
                        null
                    }
                }
            }

            SERVER_2_CLIENT_UUID -> {
                handleServerToClientMessage(event.characteristic, event.value, firstByte)
            }

            else -> {
                null
            }
        }?.let { _events.tryEmit(it) }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun handleServerToClientMessage(
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        firstByte: Byte
    ): GattClientEvent? = when (val result = reassembler.accept(characteristic.uuid, value)) {
        is MessageReassembler.Result.Incomplete -> {
            logger.debug(
                logTag,
                "Chunked 'Server2Client' characteristic update: " +
                    "${value.drop(1).size} bytes received"
            )
            // don't emit a message event until the message is complete.
            null
        }

        is MessageReassembler.Result.ExceededMaxBuffer -> {
            handleExceededMaxBufferSize()
            null
        }

        is MessageReassembler.Result.Complete -> {
            GattClientEvent.Message(uuid = characteristic.uuid, value = result.message).also {
                logger.debug(
                    logTag,
                    "Completed 'Server2Client' message transfer: ${it.value.size} bytes"
                )
            }
        }

        is MessageReassembler.Result.InvalidPrefix -> {
            GattClientEvent.Error(GattClientError.INVALID_MESSAGE_PREFIX).also {
                logger.debug(
                    logTag,
                    "Received invalid status byte: ${firstByte.toHexString()}"
                )
                reassembler.reset(characteristic.uuid)
            }
        }
    }

    /**
     * Handles when the accumulated BLE buffer exceeds the configured maximum size.
     * Sends the session end command to the holder, then closes the connection and emits
     * an error to trigger session failure and destruction.
     */
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun handleExceededMaxBufferSize() {
        isTerminating = true
        coroutineScope.launch {
            notifySessionEnd()
            delay(BLE_SEND_NOTIFICATION_DELAY.milliseconds)
            disconnect()
            _events.tryEmit(GattClientEvent.Error(GattClientError.EXCEEDED_MAX_BUFFER_SIZE))
        }
    }

    companion object {

        /** Fallback (ms) for the START write confirmation so a missing callback cannot stall setup. */
        const val START_CONFIRMATION_TIMEOUT: Long = 200L

        /**
         * Fallback (ms) for `onMtuChanged` after a successful `requestMtu`, so a callback that
         * is never delivered cannot stall setup. The MTU stays at the minimum in that case.
         */
        const val MTU_CALLBACK_TIMEOUT: Long = 2000L

        /**
         * Default maximum receive buffer size for the verifier role (2MB).
         * The verifier receives a DeviceResponse which may include an ISO 18013-5 portrait
         * image (up to ~1MB). With CBOR encoding, MSO, issuer signatures, and AES-GCM
         * encryption overhead, the total payload can reach ~1.5MB.
         */
        const val DEFAULT_MAX_RECEIVE_BUFFER_SIZE: Int = 2 * 1024 * 1024
    }
}

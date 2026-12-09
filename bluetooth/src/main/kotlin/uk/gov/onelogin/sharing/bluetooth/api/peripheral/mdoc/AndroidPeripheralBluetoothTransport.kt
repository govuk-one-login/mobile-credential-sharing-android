package uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import java.util.UUID
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.gov.logging.api.v3.Logger
import uk.gov.onelogin.sharing.bluetooth.api.advertising.AdvertiserState
import uk.gov.onelogin.sharing.bluetooth.api.advertising.BleAdvertiseData
import uk.gov.onelogin.sharing.bluetooth.api.advertising.BleAdvertiser
import uk.gov.onelogin.sharing.bluetooth.api.advertising.StartAdvertisingException
import uk.gov.onelogin.sharing.bluetooth.api.core.BluetoothStateMonitor
import uk.gov.onelogin.sharing.bluetooth.api.core.BluetoothStatus
import uk.gov.onelogin.sharing.bluetooth.api.core.MessageSender
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.GattServerEvent
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.GattServerManager
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.SessionEndStateQueued
import uk.gov.onelogin.sharing.bluetooth.internal.core.BLE_SEND_NOTIFICATION_DELAY
import uk.gov.onelogin.sharing.core.coroutines.CoroutineNameExt.asCoroutineName
import uk.gov.onelogin.sharing.core.di.ApplicationScope
import uk.gov.onelogin.sharing.core.logger.logTag

@ContributesBinding(scope = AppScope::class, binding = binding<PeripheralBluetoothTransport>())
@SingleIn(AppScope::class)
class AndroidPeripheralBluetoothTransport(
    private val bleAdvertiser: BleAdvertiser,
    private val gattServerManager: GattServerManager,
    private val bluetoothStateMonitor: BluetoothStateMonitor,
    @param:ApplicationScope private val coroutineScope: CoroutineScope,
    private val logger: Logger,
    private val ioDispatcher: CoroutineContext = Dispatchers.IO
) : PeripheralBluetoothTransport,
    MessageSender by gattServerManager {

    private val serverEventTransformer = GattServerEventToPeripheralBluetoothState(logger)

    private val _state = MutableStateFlow<PeripheralBluetoothState>(PeripheralBluetoothState.Idle)
    override val state: StateFlow<PeripheralBluetoothState> = _state

    internal var monitoringJob: Job = monitorServerEvents()

    @Volatile
    internal var isServiceReady: Boolean = false

    override suspend fun reset() {
        _state.value = PeripheralBluetoothState.Idle
        cancelCurrentJobs()
        gattServerManager.cancelCurrentConnection()
        gattServerManager.close()
        stopAdvertising()
        bluetoothStateMonitor.stop()
        bluetoothStateMonitor.reset()
    }

    private fun cancelCurrentJobs() {
        monitoringJob.cancel()
        monitoringJob = monitorServerEvents()
    }

    private fun monitorServerEvents(): Job = coroutineScope.launch(
        ioDispatcher + "$logTag.BluetoothMonitoring".asCoroutineName(),
        start = CoroutineStart.LAZY
    ) {
        launch("$logTag.MonitorBluetoothState".asCoroutineName()) {
            bluetoothStateMonitor.states.distinctUntilChanged().filter(
                BluetoothStatus::isOff
            ).map {
                PeripheralBluetoothState.Error(
                    PeripheralBluetoothTransportError.BLUETOOTH_TURNED_OFF
                )
            }.collect { error ->
                _state.value = error
            }
        }
        launch("$logTag.HandleAdvertiserState".asCoroutineName()) {
            bleAdvertiser.state.collect {
                handleAdvertiserState(it)
            }
        }
        launch("$logTag.HandleGattServerEvent".asCoroutineName()) {
            gattServerManager.events.distinctUntilChanged().collect {
                handleGattEvent(it)
            }
        }
    }

    override suspend fun start(serviceUuid: UUID): Unit = withContext(
        ioDispatcher + "$logTag.Start".asCoroutineName()
    ) {
        cancelCurrentJobs()
        isServiceReady = false
        _state.value = PeripheralBluetoothState.Idle

        monitoringJob.start()
        bluetoothStateMonitor.start()
        gattServerManager.open(serviceUuid)
    }

    private suspend fun startAdvertising(serviceUuid: UUID) {
        try {
            bleAdvertiser.startAdvertise(BleAdvertiseData(serviceUuid))
        } catch (e: StartAdvertisingException) {
            logger.error(logTag, "Error starting advertising: ${e.error}", e)
            _state.value =
                PeripheralBluetoothState.Error(PeripheralBluetoothTransportError.ADVERTISING_FAILED)
        }
    }

    override suspend fun stop(sendEndCommand: Boolean): Unit =
        withContext(ioDispatcher + "$logTag.Stop".asCoroutineName()) {
            cancelCurrentJobs()
            if (sendEndCommand) {
                notifySessionEnd()
            }
            bluetoothStateMonitor.stop()
            stopAdvertising()
            gattServerManager.close()
            _state.value = PeripheralBluetoothState.Idle
        }

    override suspend fun notifySessionEnd(): Unit = withContext(
        ioDispatcher + "$logTag.NotifySessionEnd".asCoroutineName()
    ) {
        val currentState = _state.value
        if (currentState is PeripheralBluetoothState.Error &&
            currentState.reason == PeripheralBluetoothTransportError.BLUETOOTH_TURNED_OFF
        ) {
            logger.debug(logTag, "END command not sent - Bluetooth is turned off")
            return@withContext
        }
        val result = gattServerManager.notifySessionEnd()
        if (result == SessionEndStateQueued.Success) {
            // allow time for the END notification to be sent before closing the GATT server
            delay(BLE_SEND_NOTIFICATION_DELAY.milliseconds)
        }
    }

    override suspend fun stopAdvertising() {
        bleAdvertiser.stopAdvertise()
        logger.debug(logTag, "Advertising ${state::class.java.simpleName}")
    }

    private fun handleAdvertiserState(state: AdvertiserState) {
        when (state) {
            is AdvertiserState.Started -> {
                isServiceReady = true
            }

            AdvertiserState.Stopping,
            is AdvertiserState.Stopped -> {
                isServiceReady = false
            }

            is AdvertiserState.Failed -> {
                _state.value =
                    PeripheralBluetoothState.Error(
                        PeripheralBluetoothTransportError.ADVERTISING_FAILED
                    )
            }

            AdvertiserState.Idle,
            AdvertiserState.Starting
            -> {
                // do nothing with intermediary advertisement states
            }
        }

        logger.debug(logTag, "Advertising ${state::class.java.simpleName}")
    }

    private fun handleGattEvent(event: GattServerEvent) {
        var suppressStateEmission = false
        when (event) {
            is GattServerEvent.Connected -> {
                if (!isServiceReady) {
                    logger.debug(
                        logTag,
                        "Rejecting connection from ${event.address} - service not ready"
                    )
                    gattServerManager.cancelCurrentConnection()
                    suppressStateEmission = true
                }
            }

            is GattServerEvent.Disconnected -> {
                if (!event.isSessionEnd &&
                    _state.value == PeripheralBluetoothState.Error(
                        PeripheralBluetoothTransportError.BLUETOOTH_TURNED_OFF
                    )
                ) {
                    logger.debug(
                        logTag,
                        "Suppressing disconnection from ${event.address} - Bluetooth is off"
                    )
                    suppressStateEmission = true
                }
            }

            is GattServerEvent.ServiceAdded -> {
                coroutineScope.launch(
                    ioDispatcher + "$logTag.StartAdvertising".asCoroutineName()
                ) {
                    startAdvertising(event.service.uuid)
                }
            }

            else -> {
                // don't perform additional logic for other events
            }
        }
        if (!suppressStateEmission) {
            event.let(serverEventTransformer::transform)?.let { bluetoothState ->
                _state.value = bluetoothState
            }
        }
        logger.debug(
            logTag,
            "Completed handling gatt server event: $event"
        )
    }
}

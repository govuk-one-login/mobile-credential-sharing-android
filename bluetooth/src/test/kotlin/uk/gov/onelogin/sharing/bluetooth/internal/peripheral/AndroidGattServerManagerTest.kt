package uk.gov.onelogin.sharing.bluetooth.internal.peripheral

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import androidx.annotation.RequiresPermission
import app.cash.turbine.test
import io.mockk.CapturingSlot
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.GattServerError
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.GattServerEvent
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.SessionEndStateQueued
import uk.gov.onelogin.sharing.bluetooth.ble.DEVICE_ADDRESS
import uk.gov.onelogin.sharing.bluetooth.internal.central.FakeGattWriter
import uk.gov.onelogin.sharing.bluetooth.internal.core.GattUuids
import uk.gov.onelogin.sharing.bluetooth.internal.core.LAST_PART
import uk.gov.onelogin.sharing.bluetooth.internal.core.MessageReassembler
import uk.gov.onelogin.sharing.bluetooth.internal.core.NON_LAST_PART
import uk.gov.onelogin.sharing.bluetooth.internal.core.SessionEndStates
import uk.gov.onelogin.sharing.bluetooth.internal.peripheral.gattcallbacks.CharacteristicWriteRequestStub
import uk.gov.onelogin.sharing.bluetooth.internal.peripheral.gattcallbacks.DescriptorWriteRequestStub.OnDescriptorWriteRequestArgs
import uk.gov.onelogin.sharing.bluetooth.internal.peripheral.service.AndroidGattServiceBuilder
import uk.gov.onelogin.sharing.bluetooth.internal.peripheral.service.GattServiceDefinition
import uk.gov.onelogin.sharing.bluetooth.internal.util.MainDispatcherRule
import uk.gov.onelogin.sharing.prerequisites.api.permissions.PermissionChecker
import uk.gov.onelogin.sharing.prerequisites.permissions.FakePermissionChecker
import uk.gov.onelogin.sharing.prerequisites.permissions.PermissionsToResultExt.toDeniedPermission

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LargeClass")
class AndroidGattServerManagerTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val context = mockk<Context>(relaxed = true)
    private val bluetoothManager = mockk<BluetoothManager>(relaxed = true)
    private val testScope = TestScope(mainDispatcherRule.testDispatcher)
    private val device = mockk<BluetoothDevice>().also {
        every { it.address } returns DEVICE_ADDRESS
    }
    private val descriptor = mockk<BluetoothGattDescriptor>()
    private val fakeGattService = AndroidGattServiceBuilder.build(
        GattServiceDefinition(
            UUID.randomUUID(),
            listOf()
        )
    )
    private val permissionResponse = mutableListOf<PermissionChecker.PermissionCheckResult>()
    private val fakePermissionChecker = FakePermissionChecker { permissionResponse }
    private val fakeGattWriter = FakeGattWriter()
    private val logger = MemorisedLogger()
    private val reassemblerFactory = MessageReassembler.Factory { max ->
        MessageReassembler(max, logger)
    }

    private lateinit var manager: AndroidGattServerManager
    private val uuid = UUID.randomUUID()

    @Before
    fun setup() {
        manager = AndroidGattServerManager(
            context = context,
            bluetoothManager = bluetoothManager,
            gattServiceFactory = { fakeGattService },
            permissionsChecker = fakePermissionChecker,
            logger = logger,
            gattWriter = fakeGattWriter,
            coroutineScope = testScope,
            reassemblerFactory = reassemblerFactory
        )
    }

    @Test
    fun `gatt server starts successfully`() {
        val (_, server) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)

        verify(exactly = 1) { server.clearServices() }
        verify(exactly = 1) { server.addService(fakeGattService) }
    }

    @Test
    fun `emits error when gatt server is not available`() = runTest {
        setupNullGattServer(bluetoothManager, context)

        manager.events.test {
            manager.open(uuid)

            val event = awaitItem()
            assert(event is GattServerEvent.Error)
            assertEquals(
                GattServerEvent.Error(GattServerError.GATT_NOT_AVAILABLE),
                event
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `gatt server starts and closes successfully`() = runTest {
        val (_, server) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)

        manager.events.test {
            manager.close()

            assertEquals(
                GattServerEvent.ServiceStopped,
                awaitItem()
            )
        }

        verify(exactly = 1) { server.clearServices() }
        verify(exactly = 1) { server.addService(fakeGattService) }
        verify(exactly = 1) { server.close() }
    }

    @Test
    fun `callbacks from the closed GATT server cannot disconnect the replacement peer`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)
        manager.open(uuid)
        val closedCallback = callbackSlot.captured
        manager.close()
        manager.open(UUID.randomUUID())
        val replacementCallback = callbackSlot.captured
        replacementCallback.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        manager.events.test {
            closedCallback.onConnectionStateChange(
                device,
                BluetoothGatt.GATT_SUCCESS,
                BluetoothProfile.STATE_DISCONNECTED
            )
            closedCallback.onServiceAdded(BluetoothGatt.GATT_FAILURE, fakeGattService)
            assertEquals(device, manager.connectedDevice)
            expectNoEvents()

            replacementCallback.onConnectionStateChange(
                device,
                BluetoothGatt.GATT_SUCCESS,
                BluetoothProfile.STATE_DISCONNECTED
            )
            assertEquals(GattServerEvent.Disconnected(DEVICE_ADDRESS, false), awaitItem())
        }
    }

    @Test
    fun `emits Connected event when device connects successfully`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)
        manager.open(uuid)

        manager.events.test {
            callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
            awaitItem()

            callbackSlot.captured.onConnectionStateChange(
                device,
                BluetoothGatt.GATT_SUCCESS,
                BluetoothProfile.STATE_CONNECTED
            )

            assertEquals(
                GattServerEvent.Connected(DEVICE_ADDRESS),
                awaitItem()
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `ignores disconnection when no connection was accepted`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)
        manager.open(uuid)

        manager.events.test {
            callbackSlot.captured.onConnectionStateChange(
                device,
                BluetoothGatt.GATT_SUCCESS,
                BluetoothProfile.STATE_DISCONNECTED
            )

            expectNoEvents()
        }
    }

    @Test
    fun `emits Disconnected after a successful connect`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)
        manager.open(uuid)

        manager.events.test {
            callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
            awaitItem()

            callbackSlot.captured.onConnectionStateChange(
                device,
                BluetoothGatt.GATT_SUCCESS,
                BluetoothProfile.STATE_CONNECTED
            )

            assertEquals(
                GattServerEvent.Connected(DEVICE_ADDRESS),
                awaitItem()
            )

            // disconnect
            callbackSlot.captured.onConnectionStateChange(
                device,
                BluetoothGatt.GATT_SUCCESS,
                BluetoothProfile.STATE_DISCONNECTED
            )

            assertEquals(
                GattServerEvent.Disconnected(DEVICE_ADDRESS, false),
                awaitItem()
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `emits Service added event`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)
        val service = mockk<BluetoothGattService>()

        manager.open(uuid)

        manager.events.test {
            callbackSlot.captured.onServiceAdded(
                BluetoothGatt.GATT_SUCCESS,
                service
            )

            assertEquals(
                GattServerEvent.ServiceAdded(
                    service = service
                ),
                awaitItem()
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `emits session state started event`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)

        manager.events.test {
            CharacteristicWriteRequestStub.writeRequestStart(
                bluetoothDevice = device,
                characteristic = mockk {
                    every { uuid } returns GattUuids.STATE_UUID
                }
            ).run {
                callbackSlot.captured.onCharacteristicWriteRequest(
                    device,
                    requestId,
                    characteristic,
                    preparedWrite,
                    responseNeeded,
                    offset,
                    value
                )
            }

            assertEquals(
                GattServerEvent.SessionStarted,
                awaitItem()
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sends success response if response is needed`() {
        val (callbackSlot, gattServer) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)

        val args = OnDescriptorWriteRequestArgs(
            device = device,
            descriptor = descriptor
        )
        callbackSlot.captured.invokeDescriptorWriteCallback(args)

        verify(exactly = 1) {
            gattServer.sendResponse(
                args.device,
                args.requestId,
                BluetoothGatt.GATT_SUCCESS,
                args.offset,
                args.value
            )
        }
    }

    @Test
    fun `does not send success response if response is not needed`() {
        val (callbackSlot, gattServer) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)

        callbackSlot.captured.invokeDescriptorWriteCallback(
            OnDescriptorWriteRequestArgs(
                device = device,
                descriptor = descriptor,
                responseNeeded = false
            )
        )

        verify(exactly = 0) {
            gattServer.sendResponse(
                any(),
                any(),
                any(),
                any(),
                any()
            )
        }
    }

    @Test
    fun `emits UnsupportedEvent for unhandled events`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)

        manager.events.test {
            callbackSlot.captured.onConnectionStateChange(
                device,
                BluetoothGatt.GATT_FAILURE,
                BluetoothProfile.STATE_CONNECTED
            )

            assertEquals(
                GattServerEvent.UnsupportedEvent(
                    address = DEVICE_ADDRESS,
                    status = BluetoothGatt.GATT_FAILURE,
                    newState = BluetoothProfile.STATE_CONNECTED
                ),
                awaitItem()
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `gatt server returns error if permissions are not granted`() = runTest {
        listOf(
            Manifest.permission.BLUETOOTH
        ).toDeniedPermission().let(permissionResponse::addAll)

        manager.events.test {
            manager.open(uuid)

            assertEquals(
                GattServerEvent.Error(
                    GattServerError.BLUETOOTH_PERMISSION_MISSING
                ),
                awaitItem()
            )
        }
    }

    private fun BluetoothGattServerCallback.invokeDescriptorWriteCallback(
        args: OnDescriptorWriteRequestArgs
    ) {
        onDescriptorWriteRequest(
            device,
            args.requestId,
            descriptor,
            args.preparedWrite,
            args.responseNeeded,
            args.offset,
            args.value
        )
    }

    private fun setupOpenGattServer(
        bluetoothManager: BluetoothManager,
        context: Context,
        gattServer: BluetoothGattServer = mockk(relaxed = true)
    ): Pair<CapturingSlot<BluetoothGattServerCallback>, BluetoothGattServer> {
        val callbackSlot = slot<BluetoothGattServerCallback>()
        every {
            bluetoothManager.openGattServer(context, capture(callbackSlot))
        } returns gattServer
        return callbackSlot to gattServer
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun setupNullGattServer(bluetoothManager: BluetoothManager, context: Context) {
        every {
            bluetoothManager.openGattServer(context, any())
        } returns null
    }

    @Test
    fun `emits no event when unknown opcode written to state characteristic`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)

        manager.events.test {
            CharacteristicWriteRequestStub.writeRequestUnknown(
                bluetoothDevice = device,
                characteristic = mockk {
                    every { uuid } returns GattUuids.STATE_UUID
                }
            ).run {
                callbackSlot.captured.onCharacteristicWriteRequest(
                    device,
                    requestId,
                    characteristic,
                    preparedWrite,
                    responseNeeded,
                    offset,
                    value
                )
            }

            expectNoEvents()
        }
    }

    @Test
    fun `emits no event when empty value written to state characteristic`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)

        manager.events.test {
            CharacteristicWriteRequestStub.writeRequestEmptyValue(
                bluetoothDevice = device,
                characteristic = mockk {
                    every { uuid } returns GattUuids.STATE_UUID
                }
            ).run {
                callbackSlot.captured.onCharacteristicWriteRequest(
                    device,
                    requestId,
                    characteristic,
                    preparedWrite,
                    responseNeeded,
                    offset,
                    value
                )
            }

            expectNoEvents()
        }
    }

    @Test
    fun `emits session end event when end command received`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)

        manager.events.test {
            CharacteristicWriteRequestStub.writeRequestEnd(
                bluetoothDevice = device,
                characteristic = mockk {
                    every { uuid } returns GattUuids.STATE_UUID
                }
            ).run {
                callbackSlot.captured.onCharacteristicWriteRequest(
                    device,
                    requestId,
                    characteristic,
                    preparedWrite,
                    responseNeeded,
                    offset,
                    value
                )
            }

            assertEquals(
                GattServerEvent.SessionEnd(SessionEndStates.SUCCESS),
                awaitItem()
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sends BLE session end command successfully when device connected`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)
        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)

        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        val result = manager.notifySessionEnd()

        assertEquals(SessionEndStateQueued.Success, result)
    }

    @Test
    fun `does not send BLE session end command when no device connected`() = runTest {
        manager.open(uuid)

        val result = manager.notifySessionEnd()

        assertEquals(SessionEndStateQueued.NoDeviceConnected, result)
    }

    @Test
    fun `returns failed state when BLE session end command fails to queue command`() = runTest {
        val fakeGattWriter = FakeGattWriter(success = false)
        val manager = AndroidGattServerManager(
            context = context,
            bluetoothManager = bluetoothManager,
            gattServiceFactory = { fakeGattService },
            permissionsChecker = fakePermissionChecker,
            logger = logger,
            gattWriter = fakeGattWriter,
            coroutineScope = testScope,
            reassemblerFactory = reassemblerFactory
        )
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)
        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)

        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        val result = manager.notifySessionEnd()

        assertEquals(SessionEndStateQueued.Failed, result)
    }

    @Test
    fun `emits message received event`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)
        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        manager.events.test {
            sendWriteRequest(callbackSlot, device, byteArrayOf(LAST_PART, 0x44, 0x55))

            assertEquals(
                GattServerEvent.MessageReceived(byteArrayOf(0x44, 0x55)),
                awaitItem()
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `ignores message from device that is not the accepted connection`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)
        val staleDevice = mockk<BluetoothDevice>().also {
            every { it.address } returns "11:22:33:44:55:66"
        }

        manager.open(uuid)
        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        manager.events.test {
            sendWriteRequest(callbackSlot, staleDevice, byteArrayOf(LAST_PART, 0x44, 0x55))

            expectNoEvents()
        }
    }

    @Test
    fun `emits error event if value is null`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)

        manager.events.test {
            manager.open(uuid)

            OnDescriptorWriteRequestArgs(
                device = device,
                descriptor = descriptor
            ).run {
                callbackSlot.captured.onDescriptorWriteRequest(
                    device,
                    requestId,
                    descriptor,
                    preparedWrite,
                    responseNeeded,
                    offset,
                    null
                )
            }

            assertEquals(
                GattServerEvent.Error(
                    GattServerError.DESCRIPTOR_WRITE_REQUEST_FAILED
                ),
                awaitItem()
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sendMessage sends single chunk with 0x00 header when data fits in one chunk`() = runTest {
        val (callbackSlot, gattServer) = setupOpenGattServer(bluetoothManager, context)
        val server2ClientChar = mockk<BluetoothGattCharacteristic>()
        val service = mockk<BluetoothGattService> {
            every { getCharacteristic(GattUuids.SERVER_2_CLIENT_UUID) } returns server2ClientChar
        }
        every { gattServer.getService(uuid) } returns service

        manager.open(uuid)
        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        val data = byteArrayOf(0x01, 0x02, 0x03)
        val result = manager.sendMessage(data)

        assert(result)
        assertEquals(1, fakeGattWriter.sentChunks.size)
        assertEquals(0x00.toByte(), fakeGattWriter.sentChunks[0][0])
        assert(fakeGattWriter.sentChunks[0].drop(1).toByteArray().contentEquals(data))
    }

    @Test
    fun `sendMessage chunks data and prefixes intermediate chunks with 0x01 and final with 0x00`() =
        runTest {
            val (callbackSlot, gattServer) = setupOpenGattServer(bluetoothManager, context)
            val server2ClientChar = mockk<BluetoothGattCharacteristic>()
            val service = mockk<BluetoothGattService> {
                every { getCharacteristic(GattUuids.SERVER_2_CLIENT_UUID) } returns
                    server2ClientChar
            }
            every { gattServer.getService(uuid) } returns service

            manager.open(uuid)
            callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
            // Simulate a small value MTU value negotiation so we get multiple chunks
            callbackSlot.captured.onMtuChanged(device, 23)
            callbackSlot.captured.onConnectionStateChange(
                device,
                BluetoothGatt.GATT_SUCCESS,
                BluetoothProfile.STATE_CONNECTED
            )

            val data = ByteArray(40) { it.toByte() } // forces 3 chunks
            val result = manager.sendMessage(data)

            assert(result)
            val chunks = fakeGattWriter.sentChunks
            // All intermediate chunks should have header 0x01
            chunks.dropLast(1).forEach { chunk ->
                assertEquals(0x01.toByte(), chunk[0])
            }
            // Final chunk should have header 0x00
            assertEquals(0x00.toByte(), chunks.last()[0])
        }

    @Test
    fun `sendMessage returns false when data is empty`() = runTest {
        val (callbackSlot, gattServer) = setupOpenGattServer(bluetoothManager, context)
        val server2ClientChar = mockk<BluetoothGattCharacteristic>()
        val service = mockk<BluetoothGattService> {
            every { getCharacteristic(GattUuids.SERVER_2_CLIENT_UUID) } returns server2ClientChar
        }
        every { gattServer.getService(uuid) } returns service

        manager.open(uuid)
        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        val result = manager.sendMessage(byteArrayOf())

        assert(!result)
        assert(fakeGattWriter.sentChunks.isEmpty())
    }

    @Test
    fun `sendMessage returns false when no device connected`() = runTest {
        val (_, gattServer) = setupOpenGattServer(bluetoothManager, context)
        every { gattServer.getService(uuid) } returns mockk()

        manager.open(uuid)

        val result = manager.sendMessage(byteArrayOf(0x01))

        assert(!result)
        assert(fakeGattWriter.sentChunks.isEmpty())
    }

    @Test
    fun `sendMessage returns false when the service characteristic cannot be found`() = runTest {
        val (callbackSlot, gattServer) = setupOpenGattServer(bluetoothManager, context)
        every { gattServer.getService(uuid) } returns null

        manager.open(uuid)
        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        val result = manager.sendMessage(byteArrayOf(0x01, 0x02))

        assert(!result)
        assert(fakeGattWriter.sentChunks.isEmpty())
    }

    @Test
    fun `sendMessage returns false when notify fails`() = runTest {
        val fakeGattWriter = FakeGattWriter(success = false)
        val manager = AndroidGattServerManager(
            context = context,
            bluetoothManager = bluetoothManager,
            gattServiceFactory = { fakeGattService },
            permissionsChecker = fakePermissionChecker,
            logger = logger,
            gattWriter = fakeGattWriter,
            coroutineScope = testScope,
            reassemblerFactory = reassemblerFactory
        )
        val (callbackSlot, gattServer) = setupOpenGattServer(bluetoothManager, context)
        val server2ClientChar = mockk<BluetoothGattCharacteristic>()
        val service = mockk<BluetoothGattService> {
            every { getCharacteristic(GattUuids.SERVER_2_CLIENT_UUID) } returns server2ClientChar
        }
        every { gattServer.getService(uuid) } returns service

        manager.open(uuid)
        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        val result = manager.sendMessage(byteArrayOf(0x01, 0x02))

        assert(!result)
    }

    @Test
    fun `sendMessage waits for onNotificationSent before sending the next chunk`() = runTest {
        val callback = openAndConnectWithSmallMtu()

        val result = async { manager.sendMessage(ByteArray(40) { it.toByte() }) }
        runCurrent()
        assertEquals(1, fakeGattWriter.sentChunks.size)

        callback.onNotificationSent(device, BluetoothGatt.GATT_SUCCESS)
        runCurrent()
        assertEquals(2, fakeGattWriter.sentChunks.size)

        callback.onNotificationSent(device, BluetoothGatt.GATT_SUCCESS)
        runCurrent()
        assertEquals(3, fakeGattWriter.sentChunks.size)

        callback.onNotificationSent(device, BluetoothGatt.GATT_SUCCESS)
        assert(result.await())
    }

    @Test
    fun `sendMessage returns false when onNotificationSent reports a failure`() = runTest {
        val callback = openAndConnectWithSmallMtu()

        val result = async { manager.sendMessage(ByteArray(40) { it.toByte() }) }
        runCurrent()
        callback.onNotificationSent(device, BluetoothGatt.GATT_FAILURE)

        assert(!result.await())
        assertEquals(1, fakeGattWriter.sentChunks.size)
    }

    @Test
    fun `sendMessage continues when onNotificationSent is not received in time`() = runTest {
        openAndConnectWithSmallMtu()

        val result = async { manager.sendMessage(ByteArray(40) { it.toByte() }) }
        advanceUntilIdle()

        assert(result.await())
        assertEquals(3, fakeGattWriter.sentChunks.size)
        assert(logger.contains("onNotificationSent not received within timeout, continuing"))
    }

    @Test
    fun `sendMessage ignores a stale onNotificationSent received before sending`() = runTest {
        val callback = openAndConnectWithSmallMtu()
        callback.onNotificationSent(device, BluetoothGatt.GATT_SUCCESS)

        val result = async { manager.sendMessage(ByteArray(40) { it.toByte() }) }
        runCurrent()

        assertEquals(1, fakeGattWriter.sentChunks.size)
        callback.onNotificationSent(device, BluetoothGatt.GATT_SUCCESS)
        callback.onNotificationSent(device, BluetoothGatt.GATT_SUCCESS)
        advanceUntilIdle()
        assert(result.await())
    }

    private fun openAndConnectWithSmallMtu(): BluetoothGattServerCallback {
        val (callbackSlot, gattServer) = setupOpenGattServer(bluetoothManager, context)
        val service = mockk<BluetoothGattService> {
            every { getCharacteristic(GattUuids.SERVER_2_CLIENT_UUID) } returns
                mockk<BluetoothGattCharacteristic>()
        }
        every { gattServer.getService(uuid) } returns service

        manager.open(uuid)
        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
        callbackSlot.captured.onMtuChanged(device, 23)
        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )
        return callbackSlot.captured
    }

    @Test
    fun `Cannot cancel a connection without knowing about the device`() = runTest {
        val (callbackSlot, gattServer) = setupOpenGattServer(bluetoothManager, context)
        manager.open(uuid)
        advanceUntilIdle()

        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)

        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        assertEquals(device, manager.connectedDevice)
        manager.cancelCurrentConnection()
        advanceUntilIdle()

        assertNull(manager.connectedDevice)
        verify(exactly = 1) { gattServer.cancelConnection(device) }
    }

    @Test
    fun `notifies session end and emits error when buffer size exceeded`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)
        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        manager.events.test {
            // Send a NON_LAST_PART chunk exceeding the 64KB default limit
            sendOversizedChunk(callbackSlot, device)
            testScope.advanceUntilIdle()

            assert(fakeGattWriter.sentChunks.isNotEmpty()) {
                "Expected session end notification to be sent"
            }
            assertEquals(
                MdocState.END.code,
                fakeGattWriter.sentChunks.last()[0]
            )

            assertEquals(
                GattServerEvent.Error(GattServerError.EXCEEDED_MAX_BUFFER_SIZE),
                awaitItem()
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `delayed overflow cleanup cannot disconnect the replacement peer`() = runTest {
        val (callbackSlot, server) = setupOpenGattServer(bluetoothManager, context)
        manager.open(uuid)
        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )
        sendOversizedChunk(callbackSlot, device)
        testScope.runCurrent()

        manager.close()
        manager.open(UUID.randomUUID())
        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        manager.events.test {
            testScope.advanceUntilIdle()
            assertEquals(device, manager.connectedDevice)
            expectNoEvents()
        }
        verify(exactly = 0) { server.cancelConnection(device) }
    }

    @Test
    fun `closes connection and emits error when buffer exceeded even if notification fails`() =
        runTest {
            val failingGattWriter = FakeGattWriter(success = false)
            val failingManager = AndroidGattServerManager(
                context = context,
                bluetoothManager = bluetoothManager,
                gattServiceFactory = { fakeGattService },
                permissionsChecker = fakePermissionChecker,
                logger = logger,
                gattWriter = failingGattWriter,
                coroutineScope = testScope,
                reassemblerFactory = reassemblerFactory
            )
            val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)

            failingManager.open(uuid)
            callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
            callbackSlot.captured.onConnectionStateChange(
                device,
                BluetoothGatt.GATT_SUCCESS,
                BluetoothProfile.STATE_CONNECTED
            )

            failingManager.events.test {
                sendOversizedChunk(callbackSlot, device)
                testScope.advanceUntilIdle()

                // Error is still emitted even though the END notification failed
                assertEquals(
                    GattServerEvent.Error(GattServerError.EXCEEDED_MAX_BUFFER_SIZE),
                    awaitItem()
                )

                // Simulate the BLE disconnect callback from Android
                callbackSlot.captured.onConnectionStateChange(
                    device,
                    BluetoothGatt.GATT_SUCCESS,
                    BluetoothProfile.STATE_DISCONNECTED
                )

                // No Disconnected event emitted — connection was already cancelled
                expectNoEvents()

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `messages received after limit exceeded are ignored`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)
        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        manager.events.test {
            sendOversizedChunk(callbackSlot, device)
            sendWriteRequest(
                callbackSlot,
                device,
                byteArrayOf(LAST_PART) + ByteArray(10) { 0x22 }
            )
            testScope.advanceUntilIdle()

            assertEquals(
                GattServerEvent.Error(GattServerError.EXCEEDED_MAX_BUFFER_SIZE),
                awaitItem()
            )
            expectNoEvents()

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `new session resets terminating state`() = runTest {
        val (callbackSlot) = setupOpenGattServer(bluetoothManager, context)

        manager.open(uuid)
        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        manager.events.test {
            sendOversizedChunk(callbackSlot, device)
            testScope.advanceUntilIdle()

            assertEquals(
                GattServerEvent.Error(GattServerError.EXCEEDED_MAX_BUFFER_SIZE),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }

        // Open a new session
        manager.open(uuid)
        callbackSlot.captured.onServiceAdded(BluetoothGatt.GATT_SUCCESS, fakeGattService)
        callbackSlot.captured.onConnectionStateChange(
            device,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED
        )

        manager.events.test {
            sendWriteRequest(
                callbackSlot,
                device,
                byteArrayOf(LAST_PART) + ByteArray(10) { 0x33 }
            )

            assertEquals(
                GattServerEvent.MessageReceived(ByteArray(10) { 0x33 }),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun sendOversizedChunk(
        callbackSlot: CapturingSlot<BluetoothGattServerCallback>,
        device: BluetoothDevice
    ) {
        sendWriteRequest(callbackSlot, device, OVERSIZED_CHUNK)
    }

    private fun sendWriteRequest(
        callbackSlot: CapturingSlot<BluetoothGattServerCallback>,
        device: BluetoothDevice,
        message: ByteArray
    ) {
        CharacteristicWriteRequestStub.writeRequestMessage(
            bluetoothDevice = device,
            characteristic = mockk {
                every { uuid } returns GattUuids.CLIENT_2_SERVER_UUID
            },
            message = message
        ).run {
            callbackSlot.captured.onCharacteristicWriteRequest(
                device,
                requestId,
                characteristic,
                preparedWrite,
                responseNeeded,
                offset,
                value
            )
        }
    }

    private companion object {
        val OVERSIZED_CHUNK = byteArrayOf(NON_LAST_PART) + ByteArray(64 * 1024 + 1) { 0x11 }
    }
}

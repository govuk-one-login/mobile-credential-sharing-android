package uk.gov.onelogin.sharing.bluetooth.internal.central

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.content.Context
import android.os.Build
import app.cash.turbine.TurbineTestContext
import app.cash.turbine.test
import io.mockk.CapturingSlot
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyCount
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.hamcrest.CoreMatchers.allOf
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.CoreMatchers.instanceOf
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.hasProperty
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.bluetooth.api.central.BluetoothGattConnectorStub
import uk.gov.onelogin.sharing.bluetooth.api.central.GattClientError
import uk.gov.onelogin.sharing.bluetooth.api.central.GattClientEvent
import uk.gov.onelogin.sharing.bluetooth.api.central.connector.BluetoothGattConnector
import uk.gov.onelogin.sharing.bluetooth.internal.central.connector.BluetoothGattConnectorImpl
import uk.gov.onelogin.sharing.bluetooth.internal.core.GattUuids
import uk.gov.onelogin.sharing.bluetooth.internal.core.GattWriter
import uk.gov.onelogin.sharing.bluetooth.internal.core.LAST_PART
import uk.gov.onelogin.sharing.bluetooth.internal.core.MessageReassembler
import uk.gov.onelogin.sharing.bluetooth.internal.core.MtuValues
import uk.gov.onelogin.sharing.bluetooth.internal.core.NON_LAST_PART
import uk.gov.onelogin.sharing.bluetooth.internal.core.SessionEndStates
import uk.gov.onelogin.sharing.bluetooth.internal.peripheral.MdocState
import uk.gov.onelogin.sharing.bluetooth.internal.util.MainDispatcherRule
import uk.gov.onelogin.sharing.bluetooth.internal.validator.FakeServiceValidator
import uk.gov.onelogin.sharing.models.mdoc.cbor.CborMapper
import uk.gov.onelogin.sharing.models.mdoc.sessionData.SessionDataDto
import uk.gov.onelogin.sharing.prerequisites.api.permissions.PermissionChecker
import uk.gov.onelogin.sharing.prerequisites.permissions.FakePermissionChecker
import uk.gov.onelogin.sharing.prerequisites.permissions.PermissionsToResultExt.toDeniedPermission

@RunWith(RobolectricTestRunner::class)
@Suppress("LargeClass")
internal class AndroidGattClientManagerTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val context = mockk<Context>(relaxed = true)
    private val bluetoothDevice = mockk<BluetoothDevice>(relaxed = true)
    private val bluetoothGatt = mockk<BluetoothGatt>(relaxed = true)
    private val permissionResponse = mutableListOf<PermissionChecker.PermissionCheckResult>()
    private val fakePermissionChecker = FakePermissionChecker { permissionResponse }
    private val fakeGattWriter = FakeGattWriter()
    private val fakeWriteQueue = FakeGattWriteQueue()

    private val fakeServiceValidator = FakeServiceValidator()
    private val logger = MemorisedLogger()
    private val uuid = UUID.randomUUID()
    private val testScope = TestScope(mainDispatcherRule.testDispatcher)

    private lateinit var manager: AndroidGattClientManager

    private fun createManager(
        gattWriter: GattWriter = fakeGattWriter,
        writeQueue: GattWriteQueue = fakeWriteQueue,
        connector: BluetoothGattConnector = BluetoothGattConnectorImpl(context)
    ) = AndroidGattClientManager(
        fakePermissionChecker,
        fakeServiceValidator,
        gattWriter,
        logger,
        writeQueue,
        testScope,
        MessageReassembler.Factory { max -> MessageReassembler(max, logger) },
        connector = connector
    )

    @Before
    fun setup() {
        manager = createManager()
    }

    @Test
    fun `returns error if permission is not granted`() = runTest {
        listOf(
            Manifest.permission.BLUETOOTH
        ).toDeniedPermission().let(permissionResponse::addAll)

        manager.events.test {
            manager.connect(
                bluetoothDevice,
                uuid
            )

            assertEquals(
                GattClientEvent.Error(
                    GattClientError.BLUETOOTH_PERMISSION_MISSING
                ),
                awaitItem()
            )
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `returns error if bluetooth gatt is null`() = runTest {
        val callbackSlot = slot<BluetoothGattCallback>()

        every {
            bluetoothDevice.connectGatt(
                context,
                any(),
                capture(callbackSlot),
                any()
            )
        } returns null

        manager.events.test {
            manager.connect(
                bluetoothDevice,
                uuid
            )

            skipItems(1)

            assertEquals(
                GattClientEvent.Error(
                    GattClientError.BLUETOOTH_GATT_NOT_AVAILABLE
                ),
                awaitItem()
            )
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `returns error if exception is thrown`() = runTest {
        every {
            bluetoothDevice.connectGatt(
                any(),
                any(),
                any(),
                any()
            )
        } throws SecurityException()

        manager.events.test {
            manager.connect(
                bluetoothDevice,
                uuid
            )

            assertEquals(
                GattClientEvent.Connecting,
                awaitItem()
            )

            assert(logger.contains("Security exception"))

            assertEquals(
                GattClientEvent.Error(
                    GattClientError.BLUETOOTH_PERMISSION_MISSING
                ),
                awaitItem()
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `emits error when service discovery is not successful`() = runTest {
        testEvents { callbackSlot ->
            callbackSlot.captured.onServicesDiscovered(
                bluetoothGatt,
                BluetoothGatt.GATT_FAILURE
            )

            assertEquals(
                GattClientEvent.Error(GattClientError.SERVICE_DISCOVERED_ERROR),
                awaitItem()
            )
        }
    }

    @Test
    fun `emits service not found when get service discovery is not successful`() = runTest {
        every { bluetoothGatt.getService(any()) } returns null

        testEvents { callbackSlot ->
            callbackSlot.captured.onServicesDiscovered(
                bluetoothGatt,
                BluetoothGatt.GATT_SUCCESS
            )

            assertEquals(
                GattClientEvent.Error(GattClientError.SERVICE_NOT_FOUND),
                awaitItem()
            )
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `emits error when discovered service is not valid`() = runTest {
        val callbackSlot = slot<BluetoothGattCallback>()
        fakeServiceValidator.errors = mutableListOf("error")

        every {
            bluetoothDevice.connectGatt(
                context,
                any(),
                capture(callbackSlot),
                any()
            )
        } returns bluetoothGatt

        manager.events.test {
            manager.connect(
                bluetoothDevice,
                uuid
            )

            assertEquals(
                GattClientEvent.Connecting,
                awaitItem()
            )

            callbackSlot.captured.onServicesDiscovered(
                bluetoothGatt,
                BluetoothGatt.GATT_SUCCESS
            )

            assertEquals(
                GattClientEvent.Error(
                    GattClientError.INVALID_SERVICE
                ),
                awaitItem()
            )
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `emits service connected when get service discovery is successful`() = runTest {
        val callbackSlot = slot<BluetoothGattCallback>()

        every {
            bluetoothDevice.connectGatt(
                context,
                any(),
                capture(callbackSlot),
                any()
            )
        } returns bluetoothGatt

        every {
            bluetoothGatt.setCharacteristicNotification(any(), true)
        } returns true

        manager.events.test {
            manager.connect(
                bluetoothDevice,
                uuid
            )

            assertEquals(
                GattClientEvent.Connecting,
                awaitItem()
            )

            callbackSlot.captured.onConnectionStateChange(
                bluetoothGatt,
                BluetoothGatt.GATT_SUCCESS,
                BluetoothGatt.STATE_CONNECTED
            )

            verify { bluetoothGatt.discoverServices() }

            assertEquals(
                GattClientEvent.Connected(bluetoothGatt.device.address),
                awaitItem()
            )
        }
    }

    @Test
    fun `requests max possible transmission unit when service discovery is successful`() = runTest {
        every {
            bluetoothGatt.setCharacteristicNotification(any(), true)
        } returns true

        testEvents { callbackSlot ->
            callbackSlot.captured.onServicesDiscovered(
                bluetoothGatt,
                BluetoothGatt.GATT_SUCCESS
            )

            verify { bluetoothGatt.requestMtu(MtuValues.MAX_MTU) }
        }
    }

    @Test
    fun `subscribes to state changes when service discovery is successful`() = runTest {
        val service = setupBluetoothGattService()

        every {
            bluetoothGatt.setCharacteristicNotification(any(), true)
        } returns true

        val stateCharacteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        every { service.getCharacteristic(GattUuids.STATE_UUID) } returns stateCharacteristic

        testEvents { callbackSlot ->
            callbackSlot.captured.onServicesDiscovered(
                bluetoothGatt,
                BluetoothGatt.GATT_SUCCESS
            )

            verify {
                bluetoothGatt.setCharacteristicNotification(
                    stateCharacteristic,
                    true
                )
            }
        }
    }

    @Test
    fun `emits error when state characteristic does not exist during subscription`() = runTest {
        val service = setupBluetoothGattService()
        every { service.getCharacteristic(GattUuids.STATE_UUID) } returns null

        testEvents { callbackSlot ->
            callbackSlot.captured.onServicesDiscovered(
                bluetoothGatt,
                BluetoothGatt.GATT_SUCCESS
            )

            assertEquals(
                GattClientEvent.Error(
                    GattClientError.INVALID_SERVICE
                ),
                awaitItem()
            )

            assert(
                logger.contains("Gatt Service does not have a state characteristic")
            )
        }
    }

    @Test
    fun `emits error when server to client characteristic does not exist during subscription`() =
        runTest {
            val service = setupBluetoothGattService()
            every { service.getCharacteristic(GattUuids.SERVER_2_CLIENT_UUID) } returns null

            testEvents { callbackSlot ->
                callbackSlot.captured.onServicesDiscovered(
                    bluetoothGatt,
                    BluetoothGatt.GATT_SUCCESS
                )

                assertEquals(
                    GattClientEvent.Error(
                        GattClientError.INVALID_SERVICE
                    ),
                    awaitItem()
                )

                assert(
                    logger.contains(INVALID_SERVICE)
                )
            }
        }

    @Test
    fun `subscribes to serverToClient messages when service discovery is successful`() = runTest {
        val service = setupBluetoothGattService()

        every {
            bluetoothGatt.setCharacteristicNotification(any(), true)
        } returns true

        val serverToClientCharacteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        every {
            service.getCharacteristic(GattUuids.STATE_UUID)
        } returns serverToClientCharacteristic

        testEvents { callbackSlot ->
            callbackSlot.captured.onServicesDiscovered(
                bluetoothGatt,
                BluetoothGatt.GATT_SUCCESS
            )

            verify {
                bluetoothGatt.setCharacteristicNotification(
                    serverToClientCharacteristic,
                    true
                )
            }
        }
    }

    @Test
    fun `sets state to start when Mtu is agreed`() = runTest {
        val stateCharacteristic = setupCccdService(hasDescriptors = false).stateCharacteristic

        testEvents { callbackSlot ->
            callbackSlot.discoverServicesAndNegotiateMtu()

            assertEquals(1, fakeGattWriter.writes)

            // Readiness is signalled only after the START write is confirmed (pacing fix).
            callbackSlot.captured.onCharacteristicWrite(
                bluetoothGatt,
                stateCharacteristic,
                BluetoothGatt.GATT_SUCCESS
            )

            assertEquals(GattClientEvent.ConnectionStateStarted, awaitItem())
        }
    }

    @Test
    fun `does not set state to start when write characteristic fails`() = runTest {
        val failingWriter = FakeGattWriter(false)
        manager = createManager(gattWriter = failingWriter)

        setupCccdService(hasDescriptors = false)

        testEvents { callbackSlot ->
            callbackSlot.discoverServicesAndNegotiateMtu()

            assertEquals(1, failingWriter.writes)

            assertNotEquals(GattClientEvent.ConnectionStateStarted, awaitItem())
        }
    }

    @Test
    fun `does not start setup when Mtu is agreed before service discovery`() = runTest {
        setupCccdService(hasDescriptors = false)

        testEvents { callbackSlot ->
            callbackSlot.captured.onMtuChanged(
                bluetoothGatt,
                MtuValues.MAX_MTU,
                BluetoothGatt.GATT_SUCCESS
            )

            assertEquals(0, fakeGattWriter.writes)
            expectNoEvents()
            assert(!logger.contains("Gatt Service does not have a state characteristic"))
        }
    }

    @Test
    fun `starts setup on service discovery when Mtu was agreed earlier`() = runTest {
        val stateCharacteristic = setupCccdService(hasDescriptors = false).stateCharacteristic

        testEvents { callbackSlot ->
            callbackSlot.captured.onMtuChanged(
                bluetoothGatt,
                MtuValues.MAX_MTU,
                BluetoothGatt.GATT_SUCCESS
            )
            callbackSlot.captured.onServicesDiscovered(bluetoothGatt, BluetoothGatt.GATT_SUCCESS)

            verify(exactly = 0) { bluetoothGatt.requestMtu(any()) }
            assertEquals(1, fakeGattWriter.writes)

            callbackSlot.captured.onCharacteristicWrite(
                bluetoothGatt,
                stateCharacteristic,
                BluetoothGatt.GATT_SUCCESS
            )
            assertEquals(GattClientEvent.ConnectionStateStarted, awaitItem())
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `duplicate Mtu callbacks do not restart setup`() = runTest {
        val mocks = setupCccdService()

        testEvents { callbackSlot ->
            callbackSlot.discoverServicesAndNegotiateMtu()
            callbackSlot.captured.onMtuChanged(
                bluetoothGatt,
                MtuValues.MAX_MTU,
                BluetoothGatt.GATT_SUCCESS
            )

            verify(exactly = 1) { bluetoothGatt.writeDescriptor(mocks.stateDescriptor) }
            verify(exactly = 0) { bluetoothGatt.writeDescriptor(mocks.s2cDescriptor) }
        }
    }

    @Test
    fun `starts setup without waiting when Mtu request cannot be made`() = runTest {
        setupCccdService(hasDescriptors = false)
        every { bluetoothGatt.requestMtu(any()) } returns false

        testEvents { callbackSlot ->
            callbackSlot.captured.onServicesDiscovered(bluetoothGatt, BluetoothGatt.GATT_SUCCESS)

            assertEquals(1, fakeGattWriter.writes)
        }
    }

    @Test
    fun `emits error when subscribing to characteristic fails`() = runTest {
        every {
            bluetoothGatt.setCharacteristicNotification(any(), true)
        } returns false

        testEvents { callbackSlot ->
            callbackSlot.captured.onServicesDiscovered(
                bluetoothGatt,
                BluetoothGatt.GATT_SUCCESS
            )

            assertEquals(
                GattClientEvent.Error(
                    GattClientError.FAILED_TO_SUBSCRIBE
                ),
                awaitItem()
            )

            verifyCount { bluetoothGatt.disconnect() }
        }
    }

    @Test
    fun `emits error when start value cannot be written to state characteristic`() = runTest {
        testEvents { callbackSlot ->
            callbackSlot.captured.onCharacteristicWrite(
                bluetoothGatt,
                mockk(relaxed = true),
                BluetoothGatt.GATT_FAILURE
            )

            assertEquals(
                GattClientEvent.Error(
                    GattClientError.FAILED_TO_START
                ),
                awaitItem()
            )

            verifyCount { bluetoothGatt.disconnect() }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun `emits service disconnected`() = runTest {
        setupCccdService(hasDescriptors = false)

        testEvents { callbackSlot ->
            // Drives writeStartState() which launches the START timeout job.
            callbackSlot.discoverServicesAndNegotiateMtu()
            assertEquals(1, fakeGattWriter.writes)

            // Peer drops the link before START is confirmed.
            callbackSlot.captured.onConnectionStateChange(
                bluetoothGatt,
                BluetoothGatt.GATT_SUCCESS,
                BluetoothGatt.STATE_DISCONNECTED
            )

            assertEquals(
                GattClientEvent.Disconnected(bluetoothGatt.device.address, false),
                awaitItem()
            )

            // The cancelled START timeout job must not emit ConnectionStateStarted late.
            testScope.advanceTimeBy(
                (AndroidGattClientManager.START_CONFIRMATION_TIMEOUT + 50).milliseconds
            )
            expectNoEvents()
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun `does not emit ConnectionStateStarted after disconnect while START pending`() = runTest {
        setupCccdService(hasDescriptors = false)

        testEvents { callbackSlot ->
            // Drives writeStartState() which launches the START timeout job.
            callbackSlot.discoverServicesAndNegotiateMtu()
            assertEquals(1, fakeGattWriter.writes)

            // Explicit teardown before START is confirmed.
            manager.disconnect()

            // Advance past the fallback timeout; the cancelled job must not fire.
            testScope.advanceTimeBy(
                (AndroidGattClientManager.START_CONFIRMATION_TIMEOUT + 50).milliseconds
            )

            expectNoEvents()
        }
    }

    @Test
    fun `emits unsupported event`() = runTest {
        testEvents { callbackSlot ->
            callbackSlot.captured.onConnectionStateChange(
                bluetoothGatt,
                BluetoothGatt.GATT_SUCCESS,
                BluetoothGatt.STATE_DISCONNECTING
            )

            assertEquals(
                GattClientEvent.UnsupportedEvent(
                    bluetoothGatt.device.address,
                    BluetoothGatt.GATT_SUCCESS,
                    BluetoothGatt.STATE_DISCONNECTING
                ),
                awaitItem()
            )
        }
    }

    @Config(sdk = [Build.VERSION_CODES.S])
    @Test
    fun `emits error and disconnects when service changed before connection setup completes`() =
        runTest {
            testEvents { callbackSlot ->
                callbackSlot.captured.onServiceChanged(bluetoothGatt)

                assertEquals(
                    GattClientEvent.Error(GattClientError.SERVICE_CHANGED),
                    awaitItem()
                )

                verifyCount { bluetoothGatt.disconnect() }
            }
        }

    @Config(sdk = [Build.VERSION_CODES.S])
    @Test
    fun `ignores service changed after connection setup has completed`() = runTest {
        val stateCharacteristic = setupCccdService(hasDescriptors = false).stateCharacteristic

        testEvents { callbackSlot ->
            callbackSlot.discoverServicesAndNegotiateMtu()
            callbackSlot.captured.onCharacteristicWrite(
                bluetoothGatt,
                stateCharacteristic,
                BluetoothGatt.GATT_SUCCESS
            )
            assertEquals(GattClientEvent.ConnectionStateStarted, awaitItem())

            callbackSlot.captured.onServiceChanged(bluetoothGatt)

            expectNoEvents()
            verify(exactly = 0) { bluetoothGatt.disconnect() }
        }
    }

    @Test
    fun `disconnect calls bluetoothGatt disconnect`() {
        manager.disconnect()

        verifyCount { bluetoothGatt.disconnect() }
        verifyCount { bluetoothGatt.close() }
    }

    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    @Test
    fun `handles incoming end command and emits SessionEnd event`() = runTest {
        setupBluetoothGattService()

        val endByte = MdocState.END.code

        val stateCharacteristic = setupCharacteristic(GattUuids.STATE_UUID)

        testEvents { callbackSlot ->
            callbackSlot.captured.onCharacteristicChanged(
                bluetoothGatt,
                stateCharacteristic,
                byteArrayOf(endByte)
            )

            assertEquals(GattClientEvent.SessionEnd(SessionEndStates.SUCCESS), awaitItem())
        }
    }

    /**
     * DCMAW-16908: AC1: Process an intermediate message packet (0x01)
     */
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    @Test
    fun `Strips chunked bytes into a completed 'Server2Client' message`() = runTest {
        setupBluetoothGattService()
        val stateCharacteristic = setupCharacteristic(GattUuids.SERVER_2_CLIENT_UUID)

        val expectedBytes = byteArrayOf(
            0,
            64,
            92,
            117,
            10,
            20,
            50
        )
        val inputBytes = expectedBytes.toList().chunked(5).map {
            it.toByteArray()
        }

        testEvents { callbackSlot ->
            inputBytes.forEach { input ->
                val prefixBytes = if (inputBytes.last().contentEquals(input)) {
                    LAST_PART
                } else {
                    NON_LAST_PART
                }

                callbackSlot.captured.onCharacteristicChanged(
                    bluetoothGatt,
                    stateCharacteristic,
                    byteArrayOf(prefixBytes) + input
                )
            }

            assertEquals(
                GattClientEvent.Message(
                    uuid = GattUuids.SERVER_2_CLIENT_UUID,
                    value = expectedBytes
                ),
                awaitItem()
            )

            inputBytes.dropLast(1).forEach { chunk ->
                assertTrue(
                    "Chunked 'Server2Client' characteristic update: ${chunk.size} bytes received"
                        in logger
                )
            }

            assertTrue(
                "Completed 'Server2Client' message transfer: ${expectedBytes.size} bytes" in logger
            )
        }
    }

    /**
     * Below API 33 the framework only invokes the deprecated
     * onCharacteristicChanged(gatt, characteristic) overload, with the value held in the
     * (shared) characteristic buffer.
     */
    @Suppress("DEPRECATION")
    @Config(sdk = [Build.VERSION_CODES.S])
    @Test
    fun `Reassembles chunked 'Server2Client' message delivered via legacy callback`() = runTest {
        setupBluetoothGattService()
        val serverToClientCharacteristic = BluetoothGattCharacteristic(
            GattUuids.SERVER_2_CLIENT_UUID,
            BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ
        )

        val expectedBytes = ByteArray(50) { it.toByte() }
        val inputBytes = expectedBytes.toList().chunked(19).map { it.toByteArray() }

        testEvents { callbackSlot ->
            inputBytes.forEachIndexed { index, input ->
                val prefixByte = if (index == inputBytes.lastIndex) LAST_PART else NON_LAST_PART
                serverToClientCharacteristic.value = byteArrayOf(prefixByte) + input

                callbackSlot.captured.onCharacteristicChanged(
                    bluetoothGatt,
                    serverToClientCharacteristic
                )
            }

            assertEquals(
                GattClientEvent.Message(
                    uuid = GattUuids.SERVER_2_CLIENT_UUID,
                    value = expectedBytes
                ),
                awaitItem()
            )
        }
    }

    /**
     * DCMAW-16908: AC2: Process a complete or final message packet (0x00)
     */
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    @Test
    fun `Strips 'END' bytes from a completed 'Server2Client' message`() = runTest {
        setupBluetoothGattService()
        val stateCharacteristic = setupCharacteristic(GattUuids.SERVER_2_CLIENT_UUID)
        val expectedBytes = SessionDataDto().toCbor(CborMapper.default)

        testEvents { callbackSlot ->
            callbackSlot.captured.onCharacteristicChanged(
                bluetoothGatt,
                stateCharacteristic,
                byteArrayOf(LAST_PART) + expectedBytes
            )

            assertEquals(
                GattClientEvent.Message(
                    uuid = GattUuids.SERVER_2_CLIENT_UUID,
                    value = expectedBytes
                ),
                awaitItem()
            )
        }

        assertTrue(
            "Completed 'Server2Client' message transfer: ${expectedBytes.size} bytes" in logger
        )
    }

    /**
     * DCMAW-16908: AC3: Reject a message packet with an invalid header byte
     */
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    @Test
    fun `Message errors occur with invalid status prefixes`() = runTest {
        setupBluetoothGattService()
        val stateCharacteristic = setupCharacteristic(GattUuids.SERVER_2_CLIENT_UUID)
        val expectedBytes = SessionDataDto().toCbor(CborMapper.default)

        testEvents { callbackSlot ->
            callbackSlot.captured.onCharacteristicChanged(
                bluetoothGatt,
                stateCharacteristic,
                byteArrayOf(0x02) + expectedBytes
            )

            assertThat(
                awaitItem(),
                allOf(
                    instanceOf(GattClientEvent.Error::class.java),
                    hasProperty(
                        "error",
                        equalTo(GattClientError.INVALID_MESSAGE_PREFIX)
                    )
                )
            )
        }

        assertTrue(
            logger.any {
                it.message.startsWith("Received invalid status byte: ")
            }
        )
    }

    @Test
    fun `writes session end to server without disconnecting`() = runTest {
        val service = setupBluetoothGattService()

        val stateCharacteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        every { service.getCharacteristic(GattUuids.STATE_UUID) } returns stateCharacteristic

        testEvents {
            val result = manager.notifySessionEnd()
            assertEquals(SessionEndStates.SUCCESS, result)

            verify(exactly = 0) { bluetoothGatt.disconnect() }
            verify(exactly = 0) { bluetoothGatt.close() }
        }
    }

    @Test
    fun `notifySessionEnd returns WRITE_TO_SERVER_FAILED when service is null`() = runTest {
        every { bluetoothGatt.getService(any()) } returns null

        testEvents {
            val result = manager.notifySessionEnd()
            assertEquals(SessionEndStates.WRITE_TO_SERVER_FAILED, result)

            assertEquals(
                GattClientEvent.Error(GattClientError.INVALID_SERVICE),
                awaitItem()
            )
        }
    }

    @Test
    fun `writes session handles error`() = runTest {
        val failingWriter = FakeGattWriter(false)
        manager = createManager(gattWriter = failingWriter)

        val service = setupBluetoothGattService()

        val stateCharacteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        every { service.getCharacteristic(GattUuids.STATE_UUID) } returns stateCharacteristic

        testEvents {
            val result = manager.notifySessionEnd()
            assertEquals(SessionEndStates.WRITE_TO_SERVER_FAILED, result)
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `writes CCCD descriptor after MTU negotiated`() = runTest {
        val mocks = setupCccdService()

        testEvents { callbackSlot ->
            callbackSlot.discoverServicesAndNegotiateMtu()

            verify { bluetoothGatt.writeDescriptor(mocks.stateDescriptor) }
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `writes next CCCD descriptor after first descriptor write succeeds`() = runTest {
        val mocks = setupCccdService()

        testEvents { callbackSlot ->
            callbackSlot.discoverServicesAndNegotiateMtu()

            callbackSlot.captured.onDescriptorWrite(
                bluetoothGatt,
                mocks.stateDescriptor,
                BluetoothGatt.GATT_SUCCESS
            )

            verify { bluetoothGatt.writeDescriptor(mocks.s2cDescriptor) }
        }
    }

    @Test
    fun `emits ConnectionStateStarted after all descriptors written and mtu negotiated`() =
        runTest {
            val mocks = setupCccdService()

            testEvents { callbackSlot ->
                callbackSlot.discoverServicesAndNegotiateMtu()

                callbackSlot.captured.onDescriptorWrite(
                    bluetoothGatt,
                    mocks.stateDescriptor,
                    BluetoothGatt.GATT_SUCCESS
                )

                callbackSlot.captured.onDescriptorWrite(
                    bluetoothGatt,
                    mocks.s2cDescriptor,
                    BluetoothGatt.GATT_SUCCESS
                )

                // Readiness is signalled only after the START write is confirmed.
                callbackSlot.captured.onCharacteristicWrite(
                    bluetoothGatt,
                    mocks.stateCharacteristic,
                    BluetoothGatt.GATT_SUCCESS
                )

                assertEquals(GattClientEvent.ConnectionStateStarted, awaitItem())
            }
        }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun `does not emit ConnectionStateStarted before START write is confirmed`() = runTest {
        val mocks = setupCccdService()

        testEvents { callbackSlot ->
            callbackSlot.discoverServicesAndNegotiateMtu()

            callbackSlot.captured.onDescriptorWrite(
                bluetoothGatt,
                mocks.stateDescriptor,
                BluetoothGatt.GATT_SUCCESS
            )
            callbackSlot.captured.onDescriptorWrite(
                bluetoothGatt,
                mocks.s2cDescriptor,
                BluetoothGatt.GATT_SUCCESS
            )

            // Readiness must NOT be signalled before START is confirmed.
            testScope.advanceTimeBy(
                (AndroidGattClientManager.START_CONFIRMATION_TIMEOUT - 1).milliseconds
            )
            expectNoEvents()

            callbackSlot.captured.onCharacteristicWrite(
                bluetoothGatt,
                mocks.stateCharacteristic,
                BluetoothGatt.GATT_SUCCESS
            )
            assertEquals(GattClientEvent.ConnectionStateStarted, awaitItem())
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun `emits ConnectionStateStarted once via timeout fallback if confirmation never arrives`() =
        runTest {
            val mocks = setupCccdService()

            testEvents { callbackSlot ->
                callbackSlot.discoverServicesAndNegotiateMtu()

                callbackSlot.captured.onDescriptorWrite(
                    bluetoothGatt,
                    mocks.stateDescriptor,
                    BluetoothGatt.GATT_SUCCESS
                )
                callbackSlot.captured.onDescriptorWrite(
                    bluetoothGatt,
                    mocks.s2cDescriptor,
                    BluetoothGatt.GATT_SUCCESS
                )

                // No confirmation: setup still progresses after the fallback window.
                advanceTimeBy(
                    (AndroidGattClientManager.START_CONFIRMATION_TIMEOUT + 1).milliseconds
                )
                assertEquals(GattClientEvent.ConnectionStateStarted, awaitItem())

                // A late confirmation must not emit a second ConnectionStateStarted.
                callbackSlot.captured.onCharacteristicWrite(
                    bluetoothGatt,
                    mocks.stateCharacteristic,
                    BluetoothGatt.GATT_SUCCESS
                )
                expectNoEvents()
            }
        }

    @Test
    fun `does not emit ConnectionStateStarted when only mtu negotiated`() = runTest {
        setupCccdService()

        testEvents { callbackSlot ->
            callbackSlot.discoverServicesAndNegotiateMtu()

            expectNoEvents()
        }
    }

    @Test
    fun `does not emit ConnectionStateStarted when only descriptors complete`() = runTest {
        setupCccdService(hasDescriptors = false)

        testEvents { callbackSlot ->
            callbackSlot.captured.onServicesDiscovered(
                bluetoothGatt,
                BluetoothGatt.GATT_SUCCESS
            )

            expectNoEvents()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `changedMtu writes pending descriptors instead of starting state`() = runTest {
        val mocks = setupCccdService()

        testEvents { callbackSlot ->
            callbackSlot.discoverServicesAndNegotiateMtu()

            verify { bluetoothGatt.writeDescriptor(mocks.stateDescriptor) }
            assertEquals(0, fakeGattWriter.writes)
        }
    }

    @Test
    fun `emits error when CCCD descriptor write fails`() = runTest {
        val mocks = setupCccdService()

        testEvents { callbackSlot ->
            callbackSlot.discoverServicesAndNegotiateMtu()

            callbackSlot.captured.onDescriptorWrite(
                bluetoothGatt,
                mocks.stateDescriptor,
                BluetoothGatt.GATT_FAILURE
            )

            assertEquals(
                GattClientEvent.Error(GattClientError.FAILED_TO_SUBSCRIBE),
                awaitItem()
            )
        }
    }

    private data class CccdMocks(
        val stateDescriptor: BluetoothGattDescriptor,
        val s2cDescriptor: BluetoothGattDescriptor,
        val stateCharacteristic: BluetoothGattCharacteristic
    )

    private fun setupCccdService(hasDescriptors: Boolean = true): CccdMocks {
        val service = setupBluetoothGattService()

        every {
            bluetoothGatt.setCharacteristicNotification(any(), true)
        } returns true
        every { bluetoothGatt.requestMtu(any()) } returns true

        val stateDescriptor = mockk<BluetoothGattDescriptor>(relaxed = true)
        val stateCharacteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        every { stateCharacteristic.uuid } returns GattUuids.STATE_UUID
        every {
            stateCharacteristic.getDescriptor(GattUuids.CLIENT_CHARACTERISTIC_CONFIG_UUID)
        } returns if (hasDescriptors) stateDescriptor else null
        every { service.getCharacteristic(GattUuids.STATE_UUID) } returns stateCharacteristic

        val s2cDescriptor = mockk<BluetoothGattDescriptor>(relaxed = true)
        val s2cCharacteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        every {
            s2cCharacteristic.getDescriptor(GattUuids.CLIENT_CHARACTERISTIC_CONFIG_UUID)
        } returns if (hasDescriptors) s2cDescriptor else null
        every { service.getCharacteristic(GattUuids.SERVER_2_CLIENT_UUID) } returns
            s2cCharacteristic

        return CccdMocks(stateDescriptor, s2cDescriptor, stateCharacteristic)
    }

    private fun CapturingSlot<BluetoothGattCallback>.discoverServicesAndNegotiateMtu() {
        captured.onServicesDiscovered(bluetoothGatt, BluetoothGatt.GATT_SUCCESS)
        captured.onMtuChanged(bluetoothGatt, MtuValues.MAX_MTU, BluetoothGatt.GATT_SUCCESS)
    }

    @Suppress("DEPRECATION")
    private suspend fun testEvents(
        validate: suspend TurbineTestContext<GattClientEvent>.(
            CapturingSlot<BluetoothGattCallback>
        ) -> Unit
    ) {
        val callbackSlot = slot<BluetoothGattCallback>()

        every {
            bluetoothDevice.connectGatt(
                context,
                any(),
                capture(callbackSlot),
                any()
            )
        } returns bluetoothGatt

        manager.events.test {
            manager.connect(
                bluetoothDevice,
                uuid
            )

            skipItems(1)

            validate(callbackSlot)
        }
    }

    @Suppress("DEPRECATION")
    private fun setupConnectedGatt(
        gattWriter: GattWriter = fakeGattWriter,
        writeQueue: GattWriteQueue = fakeWriteQueue
    ): Pair<AndroidGattClientManager, CapturingSlot<BluetoothGattCallback>> {
        val callbackSlot = slot<BluetoothGattCallback>()
        every {
            bluetoothDevice.connectGatt(context, any(), capture(callbackSlot), any())
        } returns bluetoothGatt
        val mgr = createManager(gattWriter, writeQueue)
        mgr.connect(bluetoothDevice, uuid)
        return mgr to callbackSlot
    }

    @Test
    fun `sendMessage with data fitting single chunk prepends 0x00 and writes once`() = runTest {
        val (mgr, callbackSlot) = setupConnectedGatt()
        val data = ByteArray(10) { it.toByte() }
        val characteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        val service = mockk<BluetoothGattService>(relaxed = true)
        every { bluetoothGatt.getService(uuid) } returns service
        every { service.getCharacteristic(GattUuids.CLIENT_2_SERVER_UUID) } returns characteristic
        every { characteristic.uuid } returns GattUuids.CLIENT_2_SERVER_UUID

        launch {
            repeat(1) {
                callbackSlot.captured.onCharacteristicWrite(
                    bluetoothGatt,
                    characteristic,
                    BluetoothGatt.GATT_SUCCESS
                )
            }
        }
        val result = mgr.sendMessage(data)

        assertEquals(true, result)
        assertEquals(1, fakeGattWriter.writes)
        assertEquals(0x00.toByte(), fakeGattWriter.sentChunks.first().first())
    }

    @Test
    fun `sendMessage with data exceeding chunk size splits and prepends 0x01 then 0x00`() =
        runTest {
            val (mgr, callbackSlot) = setupConnectedGatt()
            callbackSlot.captured.onMtuChanged(
                bluetoothGatt,
                MtuValues.MIN_MTU,
                BluetoothGatt.GATT_SUCCESS
            )
            fakeGattWriter.reset()
            val data = ByteArray(30) { it.toByte() }
            val characteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
            val service = mockk<BluetoothGattService>(relaxed = true)
            every { bluetoothGatt.getService(uuid) } returns service
            every { service.getCharacteristic(GattUuids.CLIENT_2_SERVER_UUID) } returns
                characteristic
            every { characteristic.uuid } returns GattUuids.CLIENT_2_SERVER_UUID

            launch {
                repeat(2) {
                    callbackSlot.captured.onCharacteristicWrite(
                        bluetoothGatt,
                        characteristic,
                        BluetoothGatt.GATT_SUCCESS
                    )
                }
            }
            val result = mgr.sendMessage(data)

            assertEquals(true, result)
            assertEquals(2, fakeGattWriter.writes)
            assertEquals(0x01.toByte(), fakeGattWriter.sentChunks[0].first())
            assertEquals(0x00.toByte(), fakeGattWriter.sentChunks[1].first())
        }

    @Test
    fun `sendMessage returns false and stops when write fails`() = runTest {
        val failingWriter = FakeGattWriter(success = false)
        val (mgr, _) = setupConnectedGatt(failingWriter)
        val data = ByteArray(10) { it.toByte() }
        val characteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        val service = mockk<BluetoothGattService>(relaxed = true)
        every { bluetoothGatt.getService(uuid) } returns service
        every { service.getCharacteristic(GattUuids.CLIENT_2_SERVER_UUID) } returns characteristic

        val result = mgr.sendMessage(data)

        assertEquals(false, result)
        assertEquals(1, failingWriter.writes)
        assert(logger.contains("Failed to write SessionEstablishment packet at offset 0"))
    }

    @Test
    fun `sendMessage returns false when BLE stack signals write confirmation failure`() = runTest {
        val failingQueue = FakeGattWriteQueue(confirmationResult = false)
        val (mgr, _) = setupConnectedGatt(writeQueue = failingQueue)
        val data = ByteArray(10) { it.toByte() }
        val characteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        val service = mockk<BluetoothGattService>(relaxed = true)
        every { bluetoothGatt.getService(uuid) } returns service
        every { service.getCharacteristic(GattUuids.CLIENT_2_SERVER_UUID) } returns characteristic
        every { characteristic.uuid } returns GattUuids.CLIENT_2_SERVER_UUID

        val result = mgr.sendMessage(data)

        assertEquals(false, result)
    }

    @Test
    fun `sendMessage logs success after final chunk written`() = runTest {
        val (mgr, callbackSlot) = setupConnectedGatt()
        val data = ByteArray(10) { it.toByte() }
        val characteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        val service = mockk<BluetoothGattService>(relaxed = true)
        every { bluetoothGatt.getService(uuid) } returns service
        every { service.getCharacteristic(GattUuids.CLIENT_2_SERVER_UUID) } returns characteristic
        every { characteristic.uuid } returns GattUuids.CLIENT_2_SERVER_UUID

        launch {
            repeat(1) {
                callbackSlot.captured.onCharacteristicWrite(
                    bluetoothGatt,
                    characteristic,
                    BluetoothGatt.GATT_SUCCESS
                )
            }
        }
        mgr.sendMessage(data)

        assert(logger.contains("Final SessionEstablishment chunk generated and sent"))
        assert(logger.contains("SessionEstablishment transmission complete"))
    }

    @Test
    fun `sendMessage logs intermediate chunk before final chunk`() = runTest {
        val (mgr, callbackSlot) = setupConnectedGatt()
        callbackSlot.captured.onMtuChanged(
            bluetoothGatt,
            MtuValues.MIN_MTU,
            BluetoothGatt.GATT_SUCCESS
        )
        fakeGattWriter.reset()
        val data = ByteArray(30) { it.toByte() }
        val characteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        val service = mockk<BluetoothGattService>(relaxed = true)
        every { bluetoothGatt.getService(uuid) } returns service
        every { service.getCharacteristic(GattUuids.CLIENT_2_SERVER_UUID) } returns characteristic
        every { characteristic.uuid } returns GattUuids.CLIENT_2_SERVER_UUID

        launch {
            repeat(2) {
                callbackSlot.captured.onCharacteristicWrite(
                    bluetoothGatt,
                    characteristic,
                    BluetoothGatt.GATT_SUCCESS
                )
            }
        }
        mgr.sendMessage(data)

        assert(
            logger.contains(
                "Intermediate SessionEstablishment chunk generated, more data will follow"
            )
        )
        assert(logger.contains("Final SessionEstablishment chunk generated and sent"))
        assert(logger.contains("SessionEstablishment transmission complete"))
    }

    @Test
    fun `chunk size is MTU minus 3 BLE overhead minus 1 ISO header`() {
        assertEquals(MtuValues.MIN_MTU - 3 - 1, MtuValues.dataChunkSize(MtuValues.MIN_MTU))
    }

    private fun setupBluetoothGattService(
        mock: BluetoothGattService = mockk(relaxed = true)
    ): BluetoothGattService {
        every { bluetoothGatt.getService(any()) } returns mock
        return mock
    }

    private fun setupCharacteristic(uuid: UUID): BluetoothGattCharacteristic {
        val stateCharacteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        every { stateCharacteristic.uuid } returns uuid
        return stateCharacteristic
    }
}

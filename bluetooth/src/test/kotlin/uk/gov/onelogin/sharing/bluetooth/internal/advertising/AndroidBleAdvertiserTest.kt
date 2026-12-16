package uk.gov.onelogin.sharing.bluetooth.internal.advertising

import android.Manifest
import app.cash.turbine.test
import java.util.UUID
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.bluetooth.api.advertising.AdvertiserState
import uk.gov.onelogin.sharing.bluetooth.api.advertising.AdvertisingError
import uk.gov.onelogin.sharing.bluetooth.api.advertising.AdvertisingFailureReason
import uk.gov.onelogin.sharing.bluetooth.api.advertising.StartAdvertisingException
import uk.gov.onelogin.sharing.bluetooth.ble.FakeBleProvider
import uk.gov.onelogin.sharing.bluetooth.ble.stubBleAdvertiseData
import uk.gov.onelogin.sharing.bluetooth.internal.util.MainDispatcherRule
import uk.gov.onelogin.sharing.prerequisites.api.permissions.PermissionChecker
import uk.gov.onelogin.sharing.prerequisites.permissions.FakePermissionChecker
import uk.gov.onelogin.sharing.prerequisites.permissions.PermissionsToResultExt.toDeniedPermission

@OptIn(ExperimentalCoroutinesApi::class)
internal class AndroidBleAdvertiserTest {
    private lateinit var bleProvider: FakeBleProvider
    private lateinit var bleAdvertiser: AndroidBleAdvertiser

    private val permissionResponse = mutableListOf<PermissionChecker.PermissionCheckResult>()

    private val permissionChecker = FakePermissionChecker { permissionResponse }
    private val logger = MemorisedLogger()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Before
    fun setUp() {
        bleProvider = FakeBleProvider()
        bleAdvertiser = AndroidBleAdvertiser(
            bleProvider,
            permissionChecker,
            logger = logger
        )
    }

    @Test
    fun `is bluetooth enabled returns true when provider is enabled`() {
        bleProvider.enabled = true
        assert(bleAdvertiser.isBluetoothEnabled())
    }

    @Test
    fun `is bluetooth enabled returns false when provider is disabled`() {
        bleProvider.enabled = false
        assert(!bleAdvertiser.isBluetoothEnabled())
    }

    @Test
    fun `has advertise permission returns true when provider has permissions`() {
        assertTrue { bleAdvertiser.hasAdvertisePermission() }
    }

    @Test
    fun `has advertise permission returns false when provider does not have permissions`() {
        listOf(
            Manifest.permission.BLUETOOTH
        ).toDeniedPermission().let(permissionResponse::addAll)
        assertFalse { bleAdvertiser.hasAdvertisePermission() }
    }

    @Test
    fun `start fails when bluetooth is not enabled`() = runTest {
        bleProvider.enabled = false

        val exception = assertFailsWith<StartAdvertisingException> {
            bleAdvertiser.startAdvertise(
                stubBleAdvertiseData()
            )
        }

        assertEquals(
            "Error: ${AdvertisingError.BLUETOOTH_DISABLED}",
            exception.message
        )
    }

    @Test
    fun `start fails when invalid UUID`() = runTest {
        val exception = assertFailsWith<StartAdvertisingException> {
            bleAdvertiser.startAdvertise(
                stubBleAdvertiseData(
                    UUID.fromString("00000000-0000-0000-0000-000000000000")
                )
            )
        }

        assertEquals(
            "Error: ${AdvertisingError.INVALID_UUID}",
            exception.message
        )
    }

    @Test
    fun `start fails when permission not granted`() = runTest {
        listOf(
            Manifest.permission.BLUETOOTH
        ).toDeniedPermission().let(permissionResponse::addAll)

        val exception = assertFailsWith<StartAdvertisingException> {
            bleAdvertiser.startAdvertise(
                stubBleAdvertiseData()
            )
        }

        assertEquals(
            "Error: ${AdvertisingError.MISSING_PERMISSION}",
            exception.message
        )
    }

    @Test
    fun `start fails when exception thrown`() = runTest {
        bleProvider.thrownOnStart = StartAdvertisingException(AdvertisingError.INTERNAL_ERROR)

        val exception = assertFailsWith<StartAdvertisingException> {
            bleAdvertiser.startAdvertise(stubBleAdvertiseData())
        }

        assertEquals(
            "Error: ${AdvertisingError.INTERNAL_ERROR}",
            exception.message
        )
    }

    @Test
    fun `success state events triggered when advertising is started`() = runTest {
        bleAdvertiser.state.test {
            assertEquals(AdvertiserState.Idle, awaitItem())

            val deferredStart = async {
                bleAdvertiser.startAdvertise(stubBleAdvertiseData())
            }

            assertEquals(AdvertiserState.Starting, awaitItem())

            // Bluetooth advertising service has started successfully
            bleProvider.triggerOnAdvertisingStarted()

            assertEquals(AdvertiserState.Started, awaitItem())

            deferredStart.await()

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `throws exception when called while state is Starting`() = runTest {
        val firstStart = async {
            bleAdvertiser.startAdvertise(stubBleAdvertiseData())
        }

        runCurrent()

        assertEquals(AdvertiserState.Starting, bleAdvertiser.state.value)

        val exception = assertFailsWith<StartAdvertisingException> {
            bleAdvertiser.startAdvertise(stubBleAdvertiseData())
        }

        assertEquals(AdvertisingError.ALREADY_IN_PROGRESS, exception.error)

        firstStart.cancelAndJoin()
    }

    @Test
    fun `throws exception when start advertising called and state is started`() = runTest {
        val firstStart = async {
            bleAdvertiser.startAdvertise(stubBleAdvertiseData())
        }

        runCurrent()

        bleProvider.triggerOnAdvertisingStarted()

        firstStart.await()

        assertEquals(AdvertiserState.Started, bleAdvertiser.state.value)

        val exception = assertFailsWith<StartAdvertisingException> {
            bleAdvertiser.startAdvertise(stubBleAdvertiseData())
        }

        assertEquals(AdvertisingError.ALREADY_IN_PROGRESS, exception.error)

        firstStart.cancelAndJoin()
    }

    @Test
    fun `failed state events triggered when advertising fails`() = runTest {
        val reason = AdvertisingFailureReason.ADVERTISER_NULL

        bleAdvertiser.state.test {
            assertEquals(AdvertiserState.Idle, awaitItem())

            val deferredStart = async {
                bleAdvertiser.startAdvertise(stubBleAdvertiseData())
            }

            runCurrent()

            assertEquals(AdvertiserState.Starting, awaitItem())

            bleProvider.triggerOnAdvertisingFailed(reason)

            assertEquals(
                AdvertiserState.Failed("start failed: $reason"),
                awaitItem()
            )

            deferredStart.await()

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `stopped event triggered when advertising is stopped by the service`() = runTest {
        bleAdvertiser.state.test {
            assertEquals(AdvertiserState.Idle, awaitItem())

            val deferredStart = async {
                bleAdvertiser.startAdvertise(stubBleAdvertiseData())
            }

            assertEquals(AdvertiserState.Starting, awaitItem())

            // Bluetooth advertising service has started successfully
            bleProvider.triggerOnAdvertisingStarted()

            assertEquals(AdvertiserState.Started, awaitItem())

            deferredStart.await()

            // Bluetooth advertising service has stopped unexpectedly
            bleProvider.triggerOnAdvertisingStopped()

            assertEquals(AdvertiserState.Stopped, awaitItem())

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `stop advertising is successful after successful start`() = runTest {
        bleAdvertiser.state.test {
            assertEquals(AdvertiserState.Idle, awaitItem())

            val deferredStart = async {
                bleAdvertiser.startAdvertise(stubBleAdvertiseData())
            }

            assertEquals(AdvertiserState.Starting, awaitItem())

            // Bluetooth advertising service has started successfully
            bleProvider.triggerOnAdvertisingStarted()

            assertEquals(AdvertiserState.Started, awaitItem())

            deferredStart.await()

            bleAdvertiser.stopAdvertise()

            assertEquals(AdvertiserState.Stopping, awaitItem())
            assertEquals(AdvertiserState.Stopped, awaitItem())

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `stop waits for the advertising callback before completing`() = runTest {
        bleProvider.confirmStopImmediately = false
        val starting = async { bleAdvertiser.startAdvertise(stubBleAdvertiseData()) }
        runCurrent()
        bleProvider.triggerOnAdvertisingStarted()
        starting.await()

        val stopping = async { bleAdvertiser.stopAdvertise() }
        runCurrent()

        assertEquals(AdvertiserState.Stopping, bleAdvertiser.state.value)
        assertFalse(stopping.isCompleted)

        bleProvider.triggerOnAdvertisingStopped()
        stopping.await()

        assertEquals(AdvertiserState.Stopped, bleAdvertiser.state.value)
    }

    @Test
    fun `missing stop acknowledgement fails and keeps replacement advertising blocked`() = runTest {
        bleProvider.confirmStopImmediately = false
        val starting = async { bleAdvertiser.startAdvertise(stubBleAdvertiseData()) }
        runCurrent()
        bleProvider.triggerOnAdvertisingStarted()
        starting.await()

        assertFailsWith<IllegalStateException> { bleAdvertiser.stopAdvertise() }
        val startFailure = assertFailsWith<StartAdvertisingException> {
            bleAdvertiser.startAdvertise(stubBleAdvertiseData())
        }

        assertEquals(AdvertisingError.ALREADY_IN_PROGRESS, startFailure.error)
    }

    @Test
    fun `cancel during start calls stop Advertising`() = runTest {
        bleAdvertiser.state.test {
            assertEquals(AdvertiserState.Idle, awaitItem())

            val startJob = async { bleAdvertiser.startAdvertise(stubBleAdvertiseData()) }

            assertEquals(AdvertiserState.Starting, awaitItem())

            startJob.cancelAndJoin()

            assertEquals(AdvertiserState.Stopping, awaitItem())
            assertEquals(AdvertiserState.Stopped, awaitItem())

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `start throws exception on timeout when provider never starts`() = runTest {
        val timedAdvertiser = AndroidBleAdvertiser(
            bleProvider = bleProvider,
            permissionChecker = permissionChecker,
            logger = logger,
            startTimeoutMs = 1_000L
        )

        val exception = assertFailsWith<StartAdvertisingException> {
            timedAdvertiser.startAdvertise(stubBleAdvertiseData())
        }

        assertEquals(AdvertisingError.START_TIMEOUT, exception.error)
    }

    @Test
    fun `start fails with internal error when provider throws IllegalStateException`() = runTest {
        bleProvider.thrownOnStart = IllegalStateException("Test exception")

        val exception = assertFailsWith<StartAdvertisingException> {
            bleAdvertiser.startAdvertise(stubBleAdvertiseData())
        }

        assertEquals(AdvertisingError.INTERNAL_ERROR, exception.error)
        assert(logger.contains("Failed to start advertising: Test exception"))
    }
}

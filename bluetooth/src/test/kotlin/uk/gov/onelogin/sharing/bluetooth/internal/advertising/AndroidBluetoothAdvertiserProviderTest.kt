package uk.gov.onelogin.sharing.bluetooth.internal.advertising

import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.BluetoothLeAdvertiser
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.bluetooth.api.adapter.FakeBluetoothAdapterProvider
import uk.gov.onelogin.sharing.bluetooth.api.advertising.AdvertisingFailureReason
import uk.gov.onelogin.sharing.bluetooth.api.advertising.AdvertisingParameters
import uk.gov.onelogin.sharing.bluetooth.api.advertising.toReason
import uk.gov.onelogin.sharing.bluetooth.ble.AdvertisingCallbackStub
import uk.gov.onelogin.sharing.bluetooth.ble.stubBleAdvertiseData

@RunWith(RobolectricTestRunner::class)
internal class AndroidBluetoothAdvertiserProviderTest {
    private val advertiser = mockk<BluetoothLeAdvertiser>(relaxed = true)
    private val logger = MemorisedLogger()
    private val adapter = FakeBluetoothAdapterProvider(
        isEnabled = true,
        advertiser = advertiser
    )
    private val provider = AndroidBluetoothAdvertiserProvider(
        bluetoothAdapter = adapter,
        logger = logger
    )
    private val callbackSlot = slot<AdvertisingSetCallback>()
    private val callback = AdvertisingCallbackStub()

    @Test
    fun `second start fails with AlreadyStarted`() {
        val callback1 = AdvertisingCallbackStub()
        val callback2 = AdvertisingCallbackStub()

        provider.startAdvertisingSet(
            AdvertisingParameters(),
            stubBleAdvertiseData(),
            callback1
        )

        provider.startAdvertisingSet(
            AdvertisingParameters(),
            stubBleAdvertiseData(),
            callback2
        )

        Assert.assertEquals(
            AdvertisingFailureReason.ALREADY_STARTED,
            callback2.advertisingFailureReason
        )
    }

    @Test
    fun `replacement cannot start while stop acknowledgement is pending`() {
        startAdvertising()
        val platformCallback = callbackSlot.captured
        val stopped = checkNotNull(provider.stopAdvertisingSet())
        Assert.assertFalse(stopped.isCompleted)
        Assert.assertSame(stopped, provider.stopAdvertisingSet())

        val attemptedReplacement = AdvertisingCallbackStub()
        provider.startAdvertisingSet(
            AdvertisingParameters(),
            stubBleAdvertiseData(),
            attemptedReplacement
        )
        Assert.assertEquals(
            AdvertisingFailureReason.ALREADY_STARTED,
            attemptedReplacement.advertisingFailureReason
        )

        platformCallback.onAdvertisingSetStopped(null)
        Assert.assertTrue(stopped.isCompleted)

        val replacement = AdvertisingCallbackStub()
        startAdvertising(replacement)
        callbackSlot.captured.onAdvertisingSetStarted(
            null,
            0,
            AdvertisingSetCallback.ADVERTISE_SUCCESS
        )
        Assert.assertTrue(replacement.started)
    }

    @Test
    fun `null advertiser returns internal error`() {
        val callback = AdvertisingCallbackStub()

        val adapter = FakeBluetoothAdapterProvider(
            isEnabled = true,
            advertiser = null
        )

        val provider = AndroidBluetoothAdvertiserProvider(
            bluetoothAdapter = adapter,
            logger = logger
        )

        provider.startAdvertisingSet(
            AdvertisingParameters(),
            stubBleAdvertiseData(),
            callback
        )

        Assert.assertEquals(
            AdvertisingFailureReason.ADVERTISER_NULL,
            callback.advertisingFailureReason
        )
    }

    @Test
    fun `onAdvertisingStarted callback triggered when advertising is started`() {
        startAdvertising()

        callbackSlot.captured.onAdvertisingSetStarted(
            null,
            0,
            AdvertisingSetCallback.ADVERTISE_SUCCESS
        )

        Assert.assertTrue(callback.started)
    }

    @Test
    fun `onAdvertisingStopped callback triggered when advertising is stopped`() {
        startAdvertising()

        callbackSlot.captured.onAdvertisingSetStarted(
            null,
            0,
            AdvertisingSetCallback.ADVERTISE_SUCCESS
        )

        callbackSlot.captured.onAdvertisingSetStopped(null)

        Assert.assertTrue(callback.stopped)
    }

    @Test
    fun `maps non-success status to onAdvertisingStarted`() {
        startAdvertising()

        val status = AdvertisingSetCallback.ADVERTISE_FAILED_TOO_MANY_ADVERTISERS
        callbackSlot.captured.onAdvertisingSetStarted(
            null,
            0,
            status
        )

        Assert.assertEquals(status.toReason(), callback.advertisingFailureReason)
    }

    @Test
    fun `stop forwards to advertiser and clears callback`() {
        startAdvertising()

        provider.stopAdvertisingSet()

        verify { advertiser.stopAdvertisingSet(callbackSlot.captured) }
    }

    @Test
    fun `callbacks from a stopped request leave its replacement registered`() {
        startAdvertising()
        val stoppedCallback = callbackSlot.captured
        provider.stopAdvertisingSet()
        stoppedCallback.onAdvertisingSetStopped(null)

        val replacement = AdvertisingCallbackStub()
        startAdvertising(replacement)
        val replacementCallback = callbackSlot.captured

        stoppedCallback.onAdvertisingSetStarted(null, 0, AdvertisingSetCallback.ADVERTISE_SUCCESS)
        stoppedCallback.onAdvertisingSetStopped(null)
        val duplicate = AdvertisingCallbackStub()
        provider.startAdvertisingSet(AdvertisingParameters(), stubBleAdvertiseData(), duplicate)

        Assert.assertFalse(callback.started)
        Assert.assertEquals(
            AdvertisingFailureReason.ALREADY_STARTED,
            duplicate.advertisingFailureReason
        )

        replacementCallback.onAdvertisingSetStarted(
            null,
            0,
            AdvertisingSetCallback.ADVERTISE_SUCCESS
        )
        Assert.assertTrue(replacement.started)
        provider.stopAdvertisingSet()
        verify(exactly = 1) { advertiser.stopAdvertisingSet(replacementCallback) }
    }

    @Test
    fun `stop surfaces security exception as failure`() = runTest {
        every {
            advertiser.stopAdvertisingSet(any())
        } throws SecurityException()

        startAdvertising()

        val stopped = checkNotNull(provider.stopAdvertisingSet())
        assertFailsWith<SecurityException> { stopped.await() }

        assert(logger.contains("Security exception"))
    }

    @Test
    fun `disabled Bluetooth releases a pending stop without a platform callback`() {
        startAdvertising()
        val stopped = checkNotNull(provider.stopAdvertisingSet())
        Assert.assertFalse(stopped.isCompleted)

        adapter.setEnabled(false)
        Assert.assertNull(provider.stopAdvertisingSet())
        Assert.assertTrue(stopped.isCompleted)
    }

    private fun startAdvertising(callback: AdvertisingCallback = this.callback) {
        every {
            advertiser.startAdvertisingSet(
                any(),
                any(),
                any(),
                any(),
                any(),
                capture(callbackSlot)
            )
        } just Runs

        provider.startAdvertisingSet(
            AdvertisingParameters(),
            stubBleAdvertiseData(),
            callback
        )
    }

    @Test
    fun `illegal argument from advertiser maps to internal error`() {
        every {
            advertiser.startAdvertisingSet(
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        } throws IllegalArgumentException("bad args")

        val callback = AdvertisingCallbackStub()

        provider.startAdvertisingSet(
            AdvertisingParameters(),
            stubBleAdvertiseData(),
            callback
        )

        Assert.assertEquals(
            AdvertisingFailureReason.ADVERTISE_FAILED_INTERNAL_ERROR,
            callback.advertisingFailureReason
        )

        assert(logger.contains("bad args"))
    }
}

package uk.gov.onelogin.sharing.bluetooth.internal.advertising

import android.Manifest
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.BluetoothLeAdvertiser
import androidx.annotation.RequiresPermission
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import uk.gov.logging.api.v3.Logger
import uk.gov.onelogin.sharing.bluetooth.api.adapter.BluetoothAdapterProvider
import uk.gov.onelogin.sharing.bluetooth.api.advertising.AdvertisingFailureReason
import uk.gov.onelogin.sharing.bluetooth.api.advertising.AdvertisingParameters
import uk.gov.onelogin.sharing.bluetooth.api.advertising.BleAdvertiseData
import uk.gov.onelogin.sharing.bluetooth.api.advertising.toReason
import uk.gov.onelogin.sharing.bluetooth.internal.mapper.AdvertisingParametersMapper
import uk.gov.onelogin.sharing.bluetooth.internal.mapper.BleAdvertiseDataMapper
import uk.gov.onelogin.sharing.core.logger.logTag

@ContributesBinding(scope = AppScope::class)
class AndroidBluetoothAdvertiserProvider(
    private val bluetoothAdapter: BluetoothAdapterProvider,
    private val logger: Logger
) : BluetoothAdvertiserProvider {
    private val advertisingLock = Any()
    private var currentRequest: AdvertisingRequest? = null

    override fun startAdvertisingSet(
        parameters: AdvertisingParameters,
        bleAdvertiseData: BleAdvertiseData,
        callback: AdvertisingCallback
    ) = synchronized(advertisingLock) {
        if (currentRequest != null) {
            callback.onAdvertisingStartFailed(AdvertisingFailureReason.ALREADY_STARTED)
            return@synchronized
        }

        val advertiser = bluetoothAdapter.getAdvertiser()
        if (advertiser == null) {
            callback.onAdvertisingStartFailed(AdvertisingFailureReason.ADVERTISER_NULL)
            return@synchronized
        }

        val request = AdvertisingRequest(advertiser, callback)
        currentRequest = request

        var registered = false
        try {
            advertiser.startAdvertisingSet(
                AdvertisingParametersMapper.toAndroid(parameters),
                BleAdvertiseDataMapper.toAndroid(bleAdvertiseData),
                null,
                null,
                null,
                request
            )
            registered = true
        } catch (e: IllegalArgumentException) {
            logger.error(logTag, e.message ?: "Illegal argument", e)
            request.fail(AdvertisingFailureReason.ADVERTISE_FAILED_INTERNAL_ERROR)
        } finally {
            if (!registered && currentRequest === request) currentRequest = null
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_ADVERTISE)
    override fun stopAdvertisingSet(): Deferred<Unit>? = synchronized(advertisingLock) {
        val request = currentRequest ?: return@synchronized null
        if (!bluetoothAdapter.isEnabled()) {
            request.finish()
            return@synchronized null
        }
        if (request.stopping) return@synchronized request.stopped

        request.stopping = true
        try {
            request.advertiser.stopAdvertisingSet(request)
        } catch (exception: SecurityException) {
            request.stopped.completeExceptionally(exception)
            logger.error(logTag, exception.message ?: "Security exception", exception)
        }
        request.stopped
    }

    private inner class AdvertisingRequest(
        val advertiser: BluetoothLeAdvertiser,
        private val callback: AdvertisingCallback
    ) : AdvertisingSetCallback() {
        val stopped = CompletableDeferred<Unit>()
        var stopping = false

        override fun onAdvertisingSetStarted(
            advertisingSet: AdvertisingSet?,
            txPower: Int,
            status: Int
        ) = synchronized(advertisingLock) {
            if (currentRequest !== this) return@synchronized
            if (status != ADVERTISE_SUCCESS) {
                fail(status.toReason())
            } else if (!stopping) {
                callback.onAdvertisingStarted()
            }
        }

        override fun onAdvertisingSetStopped(advertisingSet: AdvertisingSet?) =
            synchronized(advertisingLock) {
                finish()
            }

        fun fail(reason: AdvertisingFailureReason) {
            if (currentRequest !== this) return
            if (stopping) {
                finish()
                return
            }
            currentRequest = null
            callback.onAdvertisingStartFailed(reason)
        }

        fun finish() {
            if (currentRequest !== this) return
            currentRequest = null
            callback.onAdvertisingStopped()
            stopped.complete(Unit)
        }
    }
}

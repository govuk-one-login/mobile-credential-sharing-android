package uk.gov.onelogin.sharing.bluetooth.internal.advertising

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import uk.gov.logging.api.v3.Logger
import uk.gov.onelogin.sharing.bluetooth.api.advertising.AdvertiserState
import uk.gov.onelogin.sharing.bluetooth.api.advertising.AdvertisingError
import uk.gov.onelogin.sharing.bluetooth.api.advertising.AdvertisingFailureReason
import uk.gov.onelogin.sharing.bluetooth.api.advertising.AdvertisingParameters
import uk.gov.onelogin.sharing.bluetooth.api.advertising.BleAdvertiseData
import uk.gov.onelogin.sharing.bluetooth.api.advertising.BleAdvertiser
import uk.gov.onelogin.sharing.bluetooth.api.advertising.StartAdvertisingException
import uk.gov.onelogin.sharing.bluetooth.internal.core.BleProvider
import uk.gov.onelogin.sharing.core.logger.logTag
import uk.gov.onelogin.sharing.prerequisites.api.permissions.BluetoothPermissions.getBluetoothPermissions
import uk.gov.onelogin.sharing.prerequisites.api.permissions.PermissionChecker

@ContributesBinding(AppScope::class)
class AndroidBleAdvertiser(
    private val bleProvider: BleProvider,
    private val permissionChecker: PermissionChecker,
    private val logger: Logger,
    private val startTimeoutMs: Long = 5_000,
    private val stopTimeoutMs: Long = 5_000
) : BleAdvertiser {

    private val _state = MutableStateFlow<AdvertiserState>(AdvertiserState.Idle)
    override val state: StateFlow<AdvertiserState> = _state

    override fun isBluetoothEnabled() = bleProvider.isBluetoothEnabled()
    override fun hasAdvertisePermission() = permissionChecker
        .checkPermissions(getBluetoothPermissions())
        .isEmpty()

    override suspend fun startAdvertise(bleAdvertiseData: BleAdvertiseData) {
        when {
            !bleProvider.isBluetoothEnabled() ->
                throw StartAdvertisingException(
                    AdvertisingError.BLUETOOTH_DISABLED
                )

            permissionChecker.checkPermissions(getBluetoothPermissions()).isNotEmpty() ->
                throw StartAdvertisingException(
                    AdvertisingError.MISSING_PERMISSION
                )

            !BleUuidValidator.isValid(bleAdvertiseData.serviceUuid) ->
                throw StartAdvertisingException(
                    AdvertisingError.INVALID_UUID
                )

            _state.value == AdvertiserState.Starting ||
                _state.value == AdvertiserState.Started ||
                _state.value == AdvertiserState.Stopping ->
                throw StartAdvertisingException(
                    AdvertisingError.ALREADY_IN_PROGRESS
                )

            else -> {
                _state.value = AdvertiserState.Starting

                try {
                    withTimeout(startTimeoutMs) {
                        start(
                            AdvertisingParameters(),
                            bleAdvertiseData
                        )
                    }
                } catch (e: TimeoutCancellationException) {
                    logger.error(logTag, "Advertising start timed out: ${e.message}", e)
                    throw StartAdvertisingException(
                        AdvertisingError.START_TIMEOUT
                    )
                } catch (e: CancellationException) {
                    logger.error(logTag, "Advertising start cancelled: ${e.message}", e)
                    throw e
                } catch (e: IllegalStateException) {
                    logger.error(logTag, "Failed to start advertising: ${e.message}", e)
                    throw StartAdvertisingException(
                        AdvertisingError.INTERNAL_ERROR
                    )
                }
            }
        }
    }

    private suspend fun start(parameters: AdvertisingParameters, data: BleAdvertiseData) =
        suspendCancellableCoroutine { continuation ->
            if (!continuation.isActive) return@suspendCancellableCoroutine

            val callback = StartAdvertisingCallback(
                onStateChange = { _state.value = it },
                continuation = continuation
            )

            try {
                bleProvider.startAdvertising(parameters, data, callback)
            } catch (e: IllegalStateException) {
                _state.value = AdvertiserState.Failed(
                    e.message ?: "exception during start advertising"
                )
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
                return@suspendCancellableCoroutine
            }

            continuation.invokeOnCancellation {
                runCatching { requestStopAdvertising() }.onFailure { exception ->
                    logger.error(logTag, "Failed to request advertising stop", exception)
                }
            }
        }

    override suspend fun stopAdvertise() {
        val acknowledgement = requestStopAdvertising() ?: return
        try {
            withTimeout(stopTimeoutMs) { acknowledgement.await() }
            _state.compareAndSet(AdvertiserState.Stopping, AdvertiserState.Stopped)
        } catch (exception: TimeoutCancellationException) {
            if (bleProvider.isBluetoothEnabled()) {
                throw IllegalStateException(
                    "Bluetooth advertising stop was not confirmed",
                    exception
                )
            }
            requestStopAdvertising()
        }
    }

    private fun requestStopAdvertising(): Deferred<Unit>? {
        _state.value = AdvertiserState.Stopping
        return bleProvider.stopAdvertising().also { acknowledgement ->
            if (acknowledgement == null) _state.value = AdvertiserState.Stopped
        }
    }
}

private class StartAdvertisingCallback(
    private val onStateChange: (AdvertiserState) -> Unit,
    private val continuation: CancellableContinuation<Unit>
) : AdvertisingCallback {
    override fun onAdvertisingStarted() {
        onStateChange(AdvertiserState.Started)
        if (continuation.isActive) continuation.resume(Unit)
    }

    override fun onAdvertisingStartFailed(reason: AdvertisingFailureReason) {
        onStateChange(AdvertiserState.Failed("start failed: $reason"))
        if (continuation.isActive) {
            continuation.resume(Unit)
        }
    }

    override fun onAdvertisingStopped() {
        onStateChange(AdvertiserState.Stopped)
        if (continuation.isActive) {
            continuation.resumeWithException(
                IllegalStateException("Advertising stopped before startup completed")
            )
        }
    }
}

package uk.gov.onelogin.sharing.bluetooth.internal.advertising

import kotlinx.coroutines.Deferred
import uk.gov.onelogin.sharing.bluetooth.api.advertising.AdvertisingParameters
import uk.gov.onelogin.sharing.bluetooth.api.advertising.BleAdvertiseData

/**
 * Provides a contract for starting and stopping Bluetooth advertising.
 *
 * Decouples the [AndroidBleAdvertiser] from the concrete Android implementation
 * details.
 */
interface BluetoothAdvertiserProvider {
    /**
     * Starts a BLE advertising with the given parameters and data.
     *
     * @param parameters The [AdvertisingParameters] for the advertising set.
     * @param bleAdvertiseData The [BleAdvertiseData] to be advertised.
     * @param callback The [AdvertisingCallback] to be notified of the advertising status.
     */
    fun startAdvertisingSet(
        parameters: AdvertisingParameters,
        bleAdvertiseData: BleAdvertiseData,
        callback: AdvertisingCallback
    )

    /**
     * Requests a stop and returns the acknowledgement for this advertising set, if active.
     */
    fun stopAdvertisingSet(): Deferred<Unit>?
}

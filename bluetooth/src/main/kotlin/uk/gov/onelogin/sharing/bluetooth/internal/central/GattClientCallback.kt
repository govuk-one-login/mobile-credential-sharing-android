package uk.gov.onelogin.sharing.bluetooth.internal.central

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.os.Build
import uk.gov.logging.api.v3.Logger
import uk.gov.onelogin.sharing.bluetooth.internal.core.GattStatus
import uk.gov.onelogin.sharing.core.logger.logTag

internal class GattClientCallback(
    private val gattEventEmitter: GattClientEventEmitter,
    private val logger: Logger
) : BluetoothGattCallback() {

    /** Logs every callback status; non-success statuses are logged as errors. */
    private fun logStatus(callback: String, status: Int, extra: String = "") {
        GattStatus.log(
            logger,
            logTag,
            status,
            "$callback: status=${GattStatus.describe(status)}$extra"
        )
    }

    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        logStatus(
            "onConnectionStateChange",
            status,
            ", newState=${GattStatus.describeState(newState)}"
        )
        gattEventEmitter.emit(
            GattEvent.ConnectionStateChange(
                gatt,
                status,
                newState
            )
        )
    }

    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
        logStatus("onServicesDiscovered", status)
        gattEventEmitter.emit(
            GattEvent.ServicesDiscovered(
                gatt,
                status
            )
        )
    }

    override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
        logStatus("onMtuChanged", status, ", mtu=$mtu")
        gattEventEmitter.emit(
            GattEvent.MtuChange(
                gatt,
                mtu,
                status
            )
        )
    }

    override fun onCharacteristicWrite(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        status: Int
    ) {
        logStatus("onCharacteristicWrite", status, ", uuid=${characteristic.uuid}")
        gattEventEmitter.emit(
            GattEvent.CharacteristicWrite(
                gatt,
                characteristic,
                status
            )
        )
    }

    override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray
    ) {
        gattEventEmitter.emit(
            GattEvent.CharacteristicChanged(
                gatt = gatt,
                characteristic = characteristic,
                value = value
            )
        )
    }

    /**
     * Pre-API 33 the framework only invokes this overload, so notifications would otherwise be
     * dropped on API 29-32. On API 33+ the framework calls the overload above instead.
     */
    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val value = characteristic.value?.copyOf() ?: byteArrayOf()
            onCharacteristicChanged(gatt, characteristic, value)
        }
    }

    override fun onDescriptorWrite(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        status: Int
    ) {
        logStatus("onDescriptorWrite", status, ", uuid=${descriptor.uuid}")
        gattEventEmitter.emit(
            GattEvent.DescriptorWrite(
                gatt = gatt,
                descriptor = descriptor,
                status = status
            )
        )
    }

    // Note: onServiceChanged requires API 31+.
    // On older devices the verifier will rely on the session inactivity timeout to recover.
    override fun onServiceChanged(gatt: BluetoothGatt) {
        gattEventEmitter.emit(GattEvent.ServiceChanged(gatt))
    }
}

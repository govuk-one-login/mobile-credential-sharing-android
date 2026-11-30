package uk.gov.onelogin.sharing.bluetooth.internal.central

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import uk.gov.onelogin.sharing.bluetooth.internal.core.GattWriter

class FakeGattWriter(val success: Boolean = true) : GattWriter {
    var writes = 0
    val sentChunks = mutableListOf<ByteArray>()
    var notifications = 0

    /**
     * Called after each notification is queued, e.g. to fire onNotificationSent
     */
    var onNotify: (() -> Unit)? = null

    fun reset() {
        writes = 0
        notifications = 0
        sentChunks.clear()
        onNotify = null
    }

    override fun writeCharacteristic(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray
    ): Boolean {
        writes++
        sentChunks.add(value)
        return success
    }

    override fun notifyAndWriteToClientCharacteristic(
        server: BluetoothGattServer,
        device: BluetoothDevice,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray
    ): Boolean {
        notifications++
        sentChunks.add(value)
        if (success) onNotify?.invoke()
        return success
    }
}

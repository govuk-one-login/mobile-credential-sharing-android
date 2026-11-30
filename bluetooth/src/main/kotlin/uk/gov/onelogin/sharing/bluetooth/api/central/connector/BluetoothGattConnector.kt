package uk.gov.onelogin.sharing.bluetooth.api.central.connector

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback

fun interface BluetoothGattConnector {
    /**
     * @throws SecurityException
     */
    fun connect(
        allowAutoConnection: Boolean,
        callback: BluetoothGattCallback,
        device: BluetoothDevice,
        transport: Int
    ): BluetoothGatt?
}

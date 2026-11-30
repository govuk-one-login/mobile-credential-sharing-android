package uk.gov.onelogin.sharing.bluetooth.internal.central.connector

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.content.Context
import androidx.annotation.RequiresPermission
import uk.gov.onelogin.sharing.bluetooth.api.central.connector.BluetoothGattConnector

class BluetoothGattConnectorImpl(
    private val context: Context
) : BluetoothGattConnector {
    /**
     * @throws SecurityException
     */
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    @Suppress("Deprecation")
    override fun connect(
        allowAutoConnection: Boolean,
        callback: BluetoothGattCallback,
        device: BluetoothDevice,
        transport: Int,
    ): BluetoothGatt? = device.connectGatt(
        context,
        allowAutoConnection,
        callback,
        transport
    )
}

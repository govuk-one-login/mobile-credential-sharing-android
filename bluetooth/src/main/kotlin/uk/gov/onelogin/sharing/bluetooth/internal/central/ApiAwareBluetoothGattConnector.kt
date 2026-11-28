package uk.gov.onelogin.sharing.bluetooth.internal.central

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattConnectionSettings
import android.content.Context
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresPermission
import uk.gov.onelogin.sharing.bluetooth.api.central.BluetoothGattConnector
import java.util.concurrent.Executor

class ApiAwareBluetoothGattConnector(
    private val cinnamonBun: BluetoothGattConnector,
    private val default: BluetoothGattConnector
) : BluetoothGattConnector {
    /**
     * @throws SecurityException
     */
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun connect(
        allowAutoConnection: Boolean,
        callback: BluetoothGattCallback,
        device: BluetoothDevice,
        transport: Int,
    ): BluetoothGatt? = when {
        isCinnamonBun -> cinnamonBun::connect
        else -> default::connect
    }.invoke(
        allowAutoConnection,
        callback,
        device,
        transport
    )

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.CINNAMON_BUN)
    val isCinnamonBun: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN
}
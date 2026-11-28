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
        isCinnamonBun -> TODO("DCMAW-24555: Implement cinnamon bun variant")

        else -> default.connect(
            allowAutoConnection = allowAutoConnection,
            callback = callback,
            device = device,
            transport = transport
        )
    }

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.CINNAMON_BUN)
    val isCinnamonBun: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN
}
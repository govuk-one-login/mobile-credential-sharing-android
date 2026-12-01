package uk.gov.onelogin.sharing.bluetooth.internal.central.connector

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattConnectionSettings
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.annotation.RequiresPermission
import java.util.concurrent.Executor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import uk.gov.onelogin.sharing.bluetooth.api.central.connector.BluetoothGattConnector

class CinnamonBunBluetoothGattConnector(
    private val executor: Executor = Dispatchers.IO.limitedParallelism(1).asExecutor()
) : BluetoothGattConnector {
    /**
     * @throws SecurityException
     */
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    @RequiresApi(Build.VERSION_CODES.CINNAMON_BUN)
    override fun connect(
        allowAutoConnection: Boolean,
        callback: BluetoothGattCallback,
        device: BluetoothDevice,
        transport: Int
    ): BluetoothGatt? = device.connectGatt(
        BluetoothGattConnectionSettings.Builder()
            .setTransport(transport)
            .setAutoConnectEnabled(allowAutoConnection)
            .build(),
        executor,
        callback
    )
}

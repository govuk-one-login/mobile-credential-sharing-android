package uk.gov.onelogin.sharing.bluetooth.internal.central.connector

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.content.Context
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresPermission
import dev.zacsweers.metro.Named
import java.util.concurrent.Executor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import uk.gov.onelogin.sharing.bluetooth.api.central.connector.BluetoothGattConnector

@Named("ApiAwareBluetoothGattConnector")
class ApiAwareBluetoothGattConnector internal constructor(
    internal val cinnamonBun: BluetoothGattConnector,
    internal val default: BluetoothGattConnector
) : BluetoothGattConnector {

    @JvmOverloads constructor(
        context: Context,
        executor: Executor = Dispatchers.IO.asExecutor()
    ) : this(
        cinnamonBun = CinnamonBunBluetoothGattConnector(executor),
        default = BluetoothGattConnectorImpl(context)
    )

    /**
     * @throws SecurityException
     */
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun connect(
        allowAutoConnection: Boolean,
        callback: BluetoothGattCallback,
        device: BluetoothDevice,
        transport: Int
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

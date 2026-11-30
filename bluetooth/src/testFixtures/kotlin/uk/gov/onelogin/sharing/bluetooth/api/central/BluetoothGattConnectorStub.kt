package uk.gov.onelogin.sharing.bluetooth.api.central

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import uk.gov.onelogin.sharing.bluetooth.api.central.connector.BluetoothGattConnector

class BluetoothGattConnectorStub(
    private val stub: () -> BluetoothGatt? = { null }
) : BluetoothGattConnector {

    constructor(
        stub: BluetoothGatt?
    ) : this(
        { stub }
    )


    var interactionCount: Int = 0
        private set

    override fun connect(
        allowAutoConnection: Boolean,
        callback: BluetoothGattCallback,
        device: BluetoothDevice,
        transport: Int
    ): BluetoothGatt? {
        interactionCount++
        return stub()
    }
}

package uk.gov.onelogin.sharing.bluetooth.internal.central.connector

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import uk.gov.onelogin.sharing.bluetooth.api.central.connector.BluetoothGattConnector
import uk.gov.onelogin.sharing.bluetooth.api.central.connector.BluetoothGattConnectorBinding

@BindingContainer
@ContributesTo(AppScope::class)
object BluetoothGattConnectorBindings {
    @Provides
    @BluetoothGattConnectorBinding
    fun providesBluetoothGattConnector(
        context: Context
    ): BluetoothGattConnector = ApiAwareBluetoothGattConnector(
        context = context,
    )
}

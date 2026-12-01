package uk.gov.onelogin.sharing.bluetooth.internal.central.connector

import android.content.Context
import io.mockk.mockk
import kotlin.test.Test
import kotlinx.coroutines.test.runTest
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.instanceOf

class BluetoothGattConnectorBindingsTest {
    private val context: Context = mockk(relaxed = true)

    private val connector by lazy {
        BluetoothGattConnectorBindings.providesBluetoothGattConnector(context)
    }

    @Test
    fun `Injects the API aware implementation`() = runTest {
        assertThat(
            connector,
            instanceOf(ApiAwareBluetoothGattConnector::class.java)
        )
    }
}

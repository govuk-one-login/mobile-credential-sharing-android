package uk.gov.onelogin.sharing.bluetooth.internal.central.connector

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattConnectionSettings
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.test.runTest
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.equalTo
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.bluetooth.internal.central.FakeClientEventEmitter
import uk.gov.onelogin.sharing.bluetooth.internal.central.GattClientCallback
import uk.gov.onelogin.sharing.bluetooth.internal.util.MainDispatcherRule

@Config(sdk = [Build.VERSION_CODES.CINNAMON_BUN])
@RunWith(AndroidJUnit4::class)
class CinnamonBunBluetoothGattConnectorTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val gatt: BluetoothGatt = mockk(relaxed = true)
    private val device: BluetoothDevice = mockk(relaxed = true)

    private val connector by lazy {
        CinnamonBunBluetoothGattConnector(
            executor = mainDispatcherRule.testDispatcher.asExecutor()
        )
    }

    @Test
    fun `Defers to the provided device`() = runTest(mainDispatcherRule.testDispatcher) {
        every {
            device.connectGatt(
                any<BluetoothGattConnectionSettings>(),
                any(),
                any()
            )
        } returns gatt

        assertThat(
            performJourney(),
            equalTo(gatt)
        )
    }

    @Test
    fun `Exceptions propagate from the connector`() = runTest(
        mainDispatcherRule.testDispatcher
    ) {
        every {
            device.connectGatt(
                any<BluetoothGattConnectionSettings>(),
                any(),
                any()
            )
        } throws SecurityException("This is a unit test")

        assertFailsWith<SecurityException> { performJourney() }
    }

    private fun performJourney(
        allowAutoConnection: Boolean = false,
        callback: GattClientCallback =
            GattClientCallback(FakeClientEventEmitter(), MemorisedLogger()),
        transport: Int = BluetoothDevice.TRANSPORT_LE
    ): BluetoothGatt? = connector.connect(
        allowAutoConnection = allowAutoConnection,
        device = device,
        callback = callback,
        transport = transport
    )
}

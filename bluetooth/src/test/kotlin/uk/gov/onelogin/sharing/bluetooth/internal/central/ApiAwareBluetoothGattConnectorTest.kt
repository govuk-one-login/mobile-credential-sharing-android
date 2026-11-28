package uk.gov.onelogin.sharing.bluetooth.internal.central

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.hamcrest.MatcherAssert.assertThat
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import uk.gov.onelogin.sharing.bluetooth.api.central.BluetoothGattConnectorStub
import uk.gov.onelogin.sharing.bluetooth.api.central.BluetoothGattConnectorStubMatchers.hasInteractionCount
import kotlin.test.Test
import kotlin.test.assertFailsWith

@RunWith(AndroidJUnit4::class)
class ApiAwareBluetoothGattConnectorTest {

    private val default = BluetoothGattConnectorStub()

    private val connector by lazy {
        ApiAwareBluetoothGattConnector(
            default = default
        )
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.BAKLAVA])
    fun `Pre-Cinnamon bun devices use the default implementation`() = runTest {
        connector.connect(
            mockk(relaxed = true),
            mockk(relaxed = true),
            mockk(relaxed = true),
            mockk(relaxed = true),
        )

        assertThat(
            default,
            hasInteractionCount(1)
        )
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.CINNAMON_BUN])
    fun `Cinnamon bun devices throw exceptions`() = runTest {
        assertFailsWith<NotImplementedError> {
            connector.connect(
                mockk(relaxed = true),
                mockk(relaxed = true),
                mockk(relaxed = true),
                mockk(relaxed = true),
            )
        }

        assertThat(
            default,
            hasInteractionCount(0)
        )
    }
}
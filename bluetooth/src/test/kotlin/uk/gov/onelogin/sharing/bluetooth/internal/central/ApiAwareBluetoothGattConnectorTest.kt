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

    private val cinnamonBun = BluetoothGattConnectorStub()
    private val default = BluetoothGattConnectorStub()

    private val connector by lazy {
        ApiAwareBluetoothGattConnector(
            cinnamonBun = cinnamonBun,
            default = default
        )
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.BAKLAVA])
    fun `Pre-Cinnamon bun devices use the default implementation`() = performJourney(
        defaultInteractionCount = 1
    )

    @Test
    @Config(sdk = [Build.VERSION_CODES.CINNAMON_BUN])
    fun `Cinnamon bun devices throw exceptions`() = performJourney(
        cinnamonBunInteractionCount = 1
    )

    private fun performJourney(
        cinnamonBunInteractionCount: Int = 0,
        defaultInteractionCount: Int = 0,
    ) = runTest {
        connector.connect(
            mockk(relaxed = true),
            mockk(relaxed = true),
            mockk(relaxed = true),
            mockk(relaxed = true),
        )

        assertThat(
            cinnamonBun,
            hasInteractionCount(cinnamonBunInteractionCount)
        )
        assertThat(
            default,
            hasInteractionCount(defaultInteractionCount)
        )
    }
}
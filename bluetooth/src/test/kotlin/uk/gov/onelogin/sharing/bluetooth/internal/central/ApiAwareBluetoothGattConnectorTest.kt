package uk.gov.onelogin.sharing.bluetooth.internal.central

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.allOf
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import uk.gov.onelogin.sharing.bluetooth.api.central.BluetoothGattConnectorStub
import uk.gov.onelogin.sharing.bluetooth.api.central.BluetoothGattConnectorStubMatchers.hasInteractionCount
import uk.gov.onelogin.sharing.bluetooth.internal.central.ApiAwareBluetoothGattConnectorMatchers.hasCinnamonBunConnector
import uk.gov.onelogin.sharing.bluetooth.internal.central.ApiAwareBluetoothGattConnectorMatchers.hasDefaultConnector
import uk.gov.onelogin.sharing.bluetooth.internal.central.connector.ApiAwareBluetoothGattConnector
import uk.gov.onelogin.sharing.bluetooth.internal.central.connector.BluetoothGattConnectorImpl
import uk.gov.onelogin.sharing.bluetooth.internal.central.connector.CinnamonBunBluetoothGattConnector
import kotlin.test.Test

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
    fun `Pre-Cinnamon bun devices interact with the default implementation`() = performJourney(
        defaultInteractionCount = 1
    )

    @Test
    @Config(sdk = [Build.VERSION_CODES.CINNAMON_BUN])
    fun `Cinnamon bun devices interact with a separate implementation`() = performJourney(
        cinnamonBunInteractionCount = 1
    )

    @Test
    fun `Secondary constructor decides implementation`() = runTest {
        val secondary = ApiAwareBluetoothGattConnector(
            context = mockk(relaxed = true),
            executor = mockk(relaxed = true)
        )

        assertThat(
            secondary,
            allOf(
                hasCinnamonBunConnector(CinnamonBunBluetoothGattConnector::class),
                hasDefaultConnector(BluetoothGattConnectorImpl::class)
            )
        )
    }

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
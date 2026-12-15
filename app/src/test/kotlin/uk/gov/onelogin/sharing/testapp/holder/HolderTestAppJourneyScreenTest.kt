package uk.gov.onelogin.sharing.testapp.holder

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import dev.zacsweers.metro.createGraphFactory
import java.security.cert.X509Certificate
import kotlin.test.Test
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestParameterInjector
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.analytics.SystemAnalyticsLogger
import uk.gov.onelogin.sharing.orchestration.FakeCredentialProvider
import uk.gov.onelogin.sharing.prerequisites.api.permissions.PermissionChecker
import uk.gov.onelogin.sharing.sdk.api.presenter.CredentialPresenter
import uk.gov.onelogin.sharing.sdk.api.shared.CredentialSharingAppGraph

@RunWith(RobolectricTestParameterInjector::class)
class HolderTestAppJourneyScreenTest {

    @get:Rule
    val composeTestRule = HolderTestAppJourneyScreenRule(createComposeRule())

    /**
     * The journey builds its own orchestrator from the Metro graph, so this needs a real
     * [CredentialSharingAppGraph] backed by the Robolectric application context.
     */
    private val presenter = object : CredentialPresenter {
        private val logger = MemorisedLogger()

        override val appGraph: CredentialSharingAppGraph =
            createGraphFactory<CredentialSharingAppGraph.Factory>().create(
                applicationContext = ApplicationProvider.getApplicationContext(),
                logger = logger,
                analyticsLogger = SystemAnalyticsLogger(logger),
                permissionChecker = PermissionChecker { emptyList() }
            )
        override val credentialProvider = FakeCredentialProvider()
        override val trustedReaderCertificates = emptyList<X509Certificate>()
    }

    @Test
    fun `Loads the 'ShareCredential' journey`() = runTest {
        composeTestRule.run {
            setContent { Render() }

            assertPrerequisitesProgressIndicatorIsDisplayed()
        }
    }

    @Composable
    private fun Render() {
        HolderTestAppJourneyScreen(component = presenter)
    }
}

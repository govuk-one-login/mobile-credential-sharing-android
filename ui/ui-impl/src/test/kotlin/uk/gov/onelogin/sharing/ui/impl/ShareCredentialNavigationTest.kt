package uk.gov.onelogin.sharing.ui.impl

import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.DialogNavigator
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.testing.TestNavHostController
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.fail
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import uk.gov.android.ui.componentsv2.rules.ComposeContentTestRuleExtensions.onNodeWithRole
import uk.gov.logging.robolectric.ShadowLogFile
import uk.gov.onelogin.sharing.analytics.StoredAnalyticsLogger
import uk.gov.onelogin.sharing.sdk.FakeCredentialPresenter

@RunWith(AndroidJUnit4::class)
@Config(
    shadows = [ShadowLog::class]
)
class ShareCredentialNavigationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val loggingFile = ShadowLogFile(fileName = this::class.java.simpleName)

    private lateinit var controller: TestNavHostController
    private var dispatcher: OnBackPressedDispatcherOwner? = null

    private val analyticsLogger = StoredAnalyticsLogger()

    private val appGraph by lazy {
        createTestAppGraph(analyticsLogger = analyticsLogger)
    }

    private val holderGraph by lazy {
        createTestHolderGraph(appGraph)
    }

    private val presenter by lazy {
        FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = holderGraph.holderOrchestrator()
        )
    }

    @Test
    fun `Leaving the composition releases the orchestrator`() = runTest {
        composeTestRule.run {
            setContent {
                controller = TestNavHostController(LocalContext.current).apply {
                    navigatorProvider.addNavigator(ComposeNavigator())
                    navigatorProvider.addNavigator(DialogNavigator())
                }
                dispatcher = LocalOnBackPressedDispatcherOwner.current
                Render()
            }

            onNodeWithRole(Role.Button).performClick()
            waitForIdle()
            runOnUiThread {
                dispatcher?.onBackPressedDispatcher?.onBackPressed() ?: fail(
                    "Couldn't perform back press!"
                )
            }
            waitForIdle()

            waitUntil(
                "Couldn't find expected log contents: ${loggingFile.readLines()}"
            ) {
                "D/ShareCredential: Released orchestrator due to UI leaving the composition" in
                    loggingFile
            }
        }
    }

    @Composable
    private fun Render() {
        NavHost(
            navController = controller,
            startDestination = "start"
        ) {
            composable(route = "start") {
                Button(
                    onClick = { controller.navigate("shareCredential") }
                ) {
                    Text("Continue")
                }
            }
            composable("shareCredential") {
                ShareCredential(
                    component = presenter
                )
            }
        }
    }
}

package uk.gov.onelogin.sharing.testapp.walkthrough

import android.content.Context
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.testing.TestNavHostController
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.onelogin.sharing.core.R as CoreR
import uk.gov.onelogin.sharing.holder.navigation.TestNavHostControllerHelper.prepareController
import uk.gov.onelogin.sharing.testapp.walkthrough.WalkthroughNavigationExt.configureWalkthrough
import uk.gov.onelogin.sharing.testapp.walkthrough.WalkthroughNavigationExt.navigateToWalkthrough

private const val START_DESTINATION = "Unit test"
private const val NAVIGATE = "Navigate"
private const val SAMPLE_STEP_COUNT = 4

@RunWith(RobolectricTestRunner::class)
class WalkthroughNavigationExtTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val resources = ApplicationProvider.getApplicationContext<Context>().resources
    private val next = resources.getString(CoreR.string.walkthrough_next)
    private val done = resources.getString(CoreR.string.walkthrough_done)
    private val close = resources.getString(CoreR.string.walkthrough_close)

    private lateinit var controller: TestNavHostController

    @Test
    fun `Walkthrough exists in the navigation graph`() {
        setNavContent()
        navigateToWalkthrough()

        composeTestRule
            .onNodeWithText("Share your licence, do not show it")
            .assertIsDisplayed()
    }

    @Test
    fun `Walkthrough shows every sample step`() {
        setNavContent()
        navigateToWalkthrough()

        listOf(
            "Use Bluetooth to connect securely",
            "Share details needed for the check",
            "Get ready to use your digital diving licence"
        ).forEach { heading ->
            composeTestRule.onNodeWithText(next).performClick()
            composeTestRule.waitUntil("Did not show '$heading'") {
                composeTestRule.onAllNodesWithText(heading).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test
    fun `Exiting the walkthrough pops it off the back stack`() {
        setNavContent()
        navigateToWalkthrough()

        composeTestRule.onNodeWithText(close).performClick()

        waitUntilBackAtStart(close)
    }

    @Test
    fun `Completing the walkthrough pops it off the back stack`() {
        setNavContent()
        navigateToWalkthrough()

        repeat(SAMPLE_STEP_COUNT - 1) {
            composeTestRule.onNodeWithText(next).performClick()
            composeTestRule.waitForIdle()
        }
        composeTestRule.onNodeWithText(done).performClick()

        waitUntilBackAtStart(done)
    }

    private fun setNavContent() {
        composeTestRule.setContent {
            controller = prepareController(LocalContext.current)

            Render()
        }
    }

    private fun navigateToWalkthrough() {
        composeTestRule.onNodeWithText(NAVIGATE).performClick()
        composeTestRule.waitUntil("Did not navigate to the walkthrough") {
            controller.currentDestination?.hasRoute<WalkthroughRoute>() == true
        }
        composeTestRule.waitForIdle()
    }

    private fun waitUntilBackAtStart(action: String) {
        composeTestRule.waitUntil("Did not leave the walkthrough via $action") {
            controller.currentBackStackEntry?.destination?.route == START_DESTINATION
        }
        composeTestRule.onNodeWithText(NAVIGATE).assertIsDisplayed()
    }

    @Composable
    private fun Render() {
        GdsTheme {
            NavHost(
                navController = controller,
                startDestination = START_DESTINATION
            ) {
                composable(START_DESTINATION) {
                    Button(onClick = { controller.navigateToWalkthrough() }) {
                        Text(NAVIGATE)
                    }
                }
                configureWalkthrough(controller)
            }
        }
    }
}

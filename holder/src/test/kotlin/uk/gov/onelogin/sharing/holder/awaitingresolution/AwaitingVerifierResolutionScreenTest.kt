package uk.gov.onelogin.sharing.holder.awaitingresolution

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestParameterInjector
import uk.gov.onelogin.sharing.core.MainDispatcherRule
import uk.gov.onelogin.sharing.holder.success.HolderSuccessViewModel
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator

@RunWith(RobolectricTestParameterInjector::class)
class AwaitingVerifierResolutionScreenTest {

    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = AwaitingVerifierResolutionScreenRule()

    private val orchestrator = FakeOrchestrator()
    private val viewModel = HolderSuccessViewModel(orchestrator)

    @Test
    fun `Title is displayed`() = runTest {
        composeTestRule.setContent {
            Render()
        }

        composeTestRule.assertTitleIsDisplayed()
    }

    @Test
    fun `Preview follows the same display as the main composable screen`() = runTest {
        composeTestRule.setContent {
            RenderPreview()
        }

        composeTestRule.assertTitleIsDisplayed()
    }

    @Test
    fun `Go back to documents dismisses the approved result once without resetting`() = runTest {
        var exitRequests = 0
        composeTestRule.setContent {
            Render(onExit = { exitRequests++ })
        }

        composeTestRule.onNodeWithText("Go back to documents").performClick()
        composeTestRule.waitUntil { exitRequests > 0 }

        assertEquals(1, exitRequests)
        assertEquals(1, orchestrator.holderStopCount)
        assertEquals(0, orchestrator.resetCount)
    }

    @Composable
    private fun Render(onExit: () -> Unit = {}) {
        AwaitingVerifierResolutionScreen(onExitJourney = onExit, viewModel = viewModel)
    }

    @Composable
    private fun RenderPreview() {
        AwaitingVerifierResolutionScreenPreview()
    }
}

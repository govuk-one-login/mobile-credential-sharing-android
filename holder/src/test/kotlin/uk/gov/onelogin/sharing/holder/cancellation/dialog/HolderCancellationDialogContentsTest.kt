package uk.gov.onelogin.sharing.holder.cancellation.dialog

import androidx.activity.ComponentDialog
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import io.mockk.mockk
import kotlin.test.Test
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.contains
import org.hamcrest.Matchers.empty
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.logging.analytics.FakeAnalyticsLogger
import uk.gov.logging.api.v3.v3dot1.logger.asLegacyEvent
import uk.gov.logging.api.v3dot1.model.TrackEvent.Button
import uk.gov.onelogin.sharing.analytics.RequiredParameterConstants.walletSharingRequiredParameters
import uk.gov.onelogin.sharing.core.MainDispatcherRule
import uk.gov.onelogin.sharing.holder.TestViewModelFactory
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState

@RunWith(AndroidJUnit4::class)
class HolderCancellationDialogContentsTest {
    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = HolderCancellationDialogContentsRule()

    private val holderState = MutableStateFlow<HolderSessionState>(
        HolderSessionState.ProcessingEstablishment()
    )
    private val orchestrator by lazy {
        FakeOrchestrator(initialHolderState = holderState)
    }
    private val analyticsLogger = FakeAnalyticsLogger()
    private val stopTheCheck: suspend () -> Unit = {
        if (holderState.value is HolderSessionState.AwaitingUserConsent) {
            orchestrator.denyConsent()
        } else {
            orchestrator.cancel()
        }
    }
    private val viewModel by lazy {
        HolderCancellationDialogViewModel(
            analyticsLogger = analyticsLogger,
            ioDispatcher = dispatcherRule.testDispatcher
        )
    }

    private val stopTheCheckEvent = Button(
        text = "Stop the check",
        params = walletSharingRequiredParameters
    ).asLegacyEvent()

    private val continueWithTheCheckEvent = Button(
        text = "Continue with the check",
        params = walletSharingRequiredParameters
    ).asLegacyEvent()

    private val welshCopy = listOf(
        "Ydych chi’n siŵr eich bod eisiau stopio’r gwiriad?",
        "Byddwch yn dod â’ch cysylltiad â’r person sy’n gwneud y gwiriad i ben. " +
            "Ni fydd eich manylion yn cael eu rhannu.",
        "Stopio’r gwiriad",
        "Parhau gyda’r gwiriad"
    )

    @Test
    fun `Validate UI contents`() = runTest {
        composeTestRule.run {
            setContent { Render() }
            assertContentsAreDisplayed()
        }
    }

    @Test
    fun `Continuing with the check dismisses the dialog and logs the button event`() = runTest {
        composeTestRule.run {
            setContent { Render() }
            performContinueWithTheCheckClick()
            waitForIdle()

            assertThat(dismissCount, equalTo(1))
        }
        assertThat(analyticsLogger, contains(continueWithTheCheckEvent))
        assertThat(orchestrator.cancelCount, equalTo(0))
    }

    @Test
    fun `Stopping the check before a request arrives cancels the journey`() = runTest {
        composeTestRule.run {
            setContent { Render() }
            performStopTheCheckClick()
            waitForIdle()
        }

        assertThat(orchestrator.cancelCount, equalTo(1))
        assertThat(orchestrator.denyConsentCount, equalTo(0))
        assertThat(analyticsLogger, contains(stopTheCheckEvent))
    }

    @Test
    fun `Stopping the check from Agree to share runs the deny behaviour`() = runTest {
        holderState.value = HolderSessionState.AwaitingUserConsent(
            request = mockk(relaxed = true),
            presentation = mockk(relaxed = true)
        )

        composeTestRule.run {
            setContent { Render() }
            performStopTheCheckClick()
            waitForIdle()
        }

        assertThat(orchestrator.denyConsentCount, equalTo(1))
        assertThat(analyticsLogger, contains(stopTheCheckEvent))
    }

    @Test
    fun `Pressing back dismisses the dialog without stopping the check or logging analytics`() =
        runTest {
            composeTestRule.run {
                setContent { Render() }
                waitForIdle()
                runOnUiThread {
                    (ShadowDialog.getLatestDialog() as ComponentDialog)
                        .onBackPressedDispatcher
                        .onBackPressed()
                }
                waitForIdle()

                assertThat(dismissCount, equalTo(1))
            }

            assertThat(orchestrator.cancelCount, equalTo(0))
            assertThat(orchestrator.denyConsentCount, equalTo(0))
            assertThat(analyticsLogger.toList(), empty())
        }

    @Config(qualifiers = "cy")
    @Test
    fun `Dialog displays the Welsh translations`() = runTest {
        composeTestRule.run {
            setContent { Render() }
            welshCopy.forEach { onNodeWithText(it).assertIsDisplayed() }
        }
    }

    @Config(qualifiers = "cy")
    @Test
    fun `Analytics for the buttons stay in English when the app is in Welsh`() = runTest {
        composeTestRule.run {
            setContent { Render() }
            onNodeWithText("Parhau gyda’r gwiriad").performClick()
            onNodeWithText("Stopio’r gwiriad").performClick()
            waitForIdle()
        }

        assertThat(analyticsLogger, contains(continueWithTheCheckEvent, stopTheCheckEvent))
    }

    @Test
    fun `Showing the dialog does not log any analytics`() = runTest {
        composeTestRule.run {
            setContent { Render() }
            waitForIdle()
        }

        assertThat(analyticsLogger.toList(), empty())
    }

    @Test
    fun `Preview follows the same display as the dialog`() = runTest {
        composeTestRule.run {
            setContent { HolderCancellationDialogPreview() }
            assertContentsAreDisplayed()
            performContinueWithTheCheckClick()
            performStopTheCheckClick()
            assertContentsAreDisplayed()
        }
    }

    @Test
    fun `Default arguments resolve the view model from the view model factory`() = runTest {
        val viewModelFactory = TestViewModelFactory(
            viewModelProviders = mapOf(HolderCancellationDialogViewModel::class to { viewModel })
        )

        composeTestRule.run {
            setContent {
                CompositionLocalProvider(LocalMetroViewModelFactory provides viewModelFactory) {
                    GdsTheme { HolderCancellationDialogContents(onStopTheCheck = stopTheCheck) }
                }
            }
            assertContentsAreDisplayed()
            performContinueWithTheCheckClick()
            performStopTheCheckClick()
            waitForIdle()
        }

        assertThat(analyticsLogger, contains(continueWithTheCheckEvent, stopTheCheckEvent))
        assertThat(orchestrator.cancelCount, equalTo(1))
    }

    @Test
    fun `Explicit modifier is applied to the dialog`() = runTest {
        composeTestRule.run {
            setContent {
                GdsTheme {
                    HolderCancellationDialogContents(
                        onStopTheCheck = stopTheCheck,
                        modifier = Modifier.testTag(DIALOG_TAG),
                        viewModel = viewModel,
                        onDismiss = composeTestRule::incrementDismissCount
                    )
                }
            }
            assertContentsAreDisplayed()
        }
    }

    @Test
    fun `Recomposing with unchanged arguments keeps the dialog working`() = runTest {
        var tick by mutableIntStateOf(0)
        val onDismiss: () -> Unit = composeTestRule::incrementDismissCount

        composeTestRule.run {
            setContent {
                GdsTheme {
                    Box {
                        Text(text = "tick $tick")
                        HolderCancellationDialogContents(
                            onStopTheCheck = stopTheCheck,
                            viewModel = viewModel,
                            onDismiss = onDismiss
                        )
                    }
                }
            }
            tick += 1
            waitForIdle()
            tick += 1
            waitForIdle()

            assertContentsAreDisplayed()
            performContinueWithTheCheckClick()
            waitForIdle()

            assertThat(dismissCount, equalTo(1))
        }
        assertThat(analyticsLogger, contains(continueWithTheCheckEvent))
    }

    @Test
    fun `Changing only onStopTheCheck uses the latest callback`() = runTest {
        assertOnlyStopTheCheckChange(viaHost = false)
    }

    @Test
    fun `Changing only onStopTheCheck through a parent uses the latest callback`() = runTest {
        assertOnlyStopTheCheckChange(viaHost = true)
    }

    @Test
    fun `Changing only onDismiss uses the latest callback`() = runTest {
        assertOnlyOnDismissChange(viaHost = false)
    }

    @Test
    fun `Changing only onDismiss through a parent uses the latest callback`() = runTest {
        assertOnlyOnDismissChange(viaHost = true)
    }

    @Test
    fun `Changing only the view model logs analytics to the latest view model`() = runTest {
        assertOnlyViewModelChange(viaHost = false)
    }

    @Test
    fun `Changing only the view model through a parent logs to the latest view model`() = runTest {
        assertOnlyViewModelChange(viaHost = true)
    }

    @Test
    fun `Recomposing a parent with unchanged arguments keeps the dialog working`() = runTest {
        val inputs = DialogInputs(
            onStopTheCheck = stopTheCheck,
            viewModel = viewModel,
            onDismiss = composeTestRule::incrementDismissCount
        )
        var tick by mutableIntStateOf(0)

        composeTestRule.run {
            setContent {
                GdsTheme {
                    Box {
                        Text(text = "tick $tick")
                        CancellationDialogHost(
                            onStopTheCheck = inputs.onStopTheCheck,
                            viewModel = inputs.viewModel,
                            onDismiss = inputs.onDismiss,
                            tick = tick
                        )
                    }
                }
            }
            tick += 1
            waitForIdle()

            performContinueWithTheCheckClick()
            performStopTheCheckClick()
            waitForIdle()

            assertThat(dismissCount, equalTo(1))
        }
        assertThat(analyticsLogger, contains(continueWithTheCheckEvent, stopTheCheckEvent))
        assertThat(orchestrator.cancelCount, equalTo(1))
    }

    @Test
    fun `Static callbacks survive recomposition`() = runTest {
        var tick by mutableIntStateOf(0)

        composeTestRule.run {
            setContent {
                GdsTheme {
                    Box {
                        Text(text = "tick $tick")
                        // Non-capturing lambda literals, which the Compose compiler treats as static
                        HolderCancellationDialogContents(
                            onStopTheCheck = {},
                            viewModel = viewModel,
                            onDismiss = {}
                        )
                    }
                }
            }
            tick += 1
            waitForIdle()

            performContinueWithTheCheckClick()
            performStopTheCheckClick()
            waitForIdle()
        }
        assertThat(analyticsLogger, contains(continueWithTheCheckEvent, stopTheCheckEvent))
        assertThat(orchestrator.cancelCount, equalTo(0))
    }

    private fun assertOnlyStopTheCheckChange(viaHost: Boolean) {
        var latestStopCount = 0
        val inputs = DialogInputs(
            onStopTheCheck = stopTheCheck,
            viewModel = viewModel,
            onDismiss = composeTestRule::incrementDismissCount
        )

        composeTestRule.run {
            setDialogContent(inputs, viaHost)
            inputs.onStopTheCheck = { latestStopCount += 1 }
            waitForIdle()

            performStopTheCheckClick()
            waitForIdle()
        }

        assertThat(latestStopCount, equalTo(1))
        assertThat(orchestrator.cancelCount, equalTo(0))
        assertThat(analyticsLogger, contains(stopTheCheckEvent))
    }

    private fun assertOnlyOnDismissChange(viaHost: Boolean) {
        var latestDismissCount = 0
        val inputs = DialogInputs(
            onStopTheCheck = stopTheCheck,
            viewModel = viewModel,
            onDismiss = composeTestRule::incrementDismissCount
        )

        composeTestRule.run {
            setDialogContent(inputs, viaHost)
            inputs.onDismiss = { latestDismissCount += 1 }
            waitForIdle()

            performContinueWithTheCheckClick()
            waitForIdle()

            assertThat(dismissCount, equalTo(0))
        }

        assertThat(latestDismissCount, equalTo(1))
        assertThat(analyticsLogger, contains(continueWithTheCheckEvent))
    }

    private fun assertOnlyViewModelChange(viaHost: Boolean) {
        val latestLogger = FakeAnalyticsLogger()
        val latestViewModel = HolderCancellationDialogViewModel(
            analyticsLogger = latestLogger,
            ioDispatcher = dispatcherRule.testDispatcher
        )
        val inputs = DialogInputs(
            onStopTheCheck = stopTheCheck,
            viewModel = viewModel,
            onDismiss = composeTestRule::incrementDismissCount
        )

        composeTestRule.run {
            setDialogContent(inputs, viaHost)
            inputs.viewModel = latestViewModel
            waitForIdle()

            performContinueWithTheCheckClick()
            performStopTheCheckClick()
            waitForIdle()

            assertThat(dismissCount, equalTo(1))
        }

        assertThat(latestLogger, contains(continueWithTheCheckEvent, stopTheCheckEvent))
        assertThat(analyticsLogger.toList(), empty())
        assertThat(orchestrator.cancelCount, equalTo(1))
    }

    /**
     * Renders the dialog either directly (arguments arrive with unknown stability) or through
     * [CancellationDialogHost], so that the Compose compiler forwards the parent's knowledge of
     * which arguments changed.
     */
    private fun setDialogContent(inputs: DialogInputs, viaHost: Boolean) {
        composeTestRule.setContent {
            GdsTheme {
                if (viaHost) {
                    CancellationDialogHost(
                        onStopTheCheck = inputs.onStopTheCheck,
                        viewModel = inputs.viewModel,
                        onDismiss = inputs.onDismiss
                    )
                } else {
                    HolderCancellationDialogContents(
                        onStopTheCheck = inputs.onStopTheCheck,
                        viewModel = inputs.viewModel,
                        onDismiss = inputs.onDismiss
                    )
                }
            }
        }
    }

    private class DialogInputs(
        onStopTheCheck: suspend () -> Unit,
        viewModel: HolderCancellationDialogViewModel,
        onDismiss: () -> Unit
    ) {
        var onStopTheCheck by mutableStateOf(onStopTheCheck)
        var viewModel by mutableStateOf(viewModel)
        var onDismiss by mutableStateOf(onDismiss)
    }

    @Composable
    private fun Render() {
        GdsTheme {
            HolderCancellationDialogContents(
                onStopTheCheck = stopTheCheck,
                viewModel = viewModel,
                onDismiss = composeTestRule::incrementDismissCount
            )
        }
    }

    private companion object {
        const val DIALOG_TAG = "holderCancellationDialog"
    }
}

/**
 * Parent composable that forwards its parameters straight into
 * [HolderCancellationDialogContents]. Because the arguments are this function's own parameters,
 * the Compose compiler passes along which of them changed, exercising the dialog's
 * "same / different" recomposition branches.
 *
 * @param tick Unused by the dialog; lets a test recompose this parent without changing any of
 * the dialog's arguments.
 *
 * Suppresses `ktlint:compose:vm-forwarding-check` because forwarding the view model is the point
 * of this test-only wrapper.
 */
@Suppress("UNUSED_PARAMETER", "ktlint:compose:vm-forwarding-check")
@Composable
private fun CancellationDialogHost(
    onStopTheCheck: suspend () -> Unit,
    viewModel: HolderCancellationDialogViewModel,
    onDismiss: () -> Unit,
    tick: Int = 0
) {
    HolderCancellationDialogContents(
        onStopTheCheck = onStopTheCheck,
        viewModel = viewModel,
        onDismiss = onDismiss
    )
}

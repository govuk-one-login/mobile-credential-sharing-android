package uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import kotlin.test.assertEquals
import kotlin.test.fail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.logging.analytics.FakeAnalyticsLogger
import uk.gov.onelogin.sharing.core.MainDispatcherRule
import uk.gov.onelogin.sharing.holder.TestViewModelFactory
import uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection.BleConnectionErrorTestData.expectedCancelEvent
import uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection.BleConnectionErrorTestData.expectedScreenEvent
import uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection.BleConnectionErrorTestData.expectedTryAgainEvent
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason

@RunWith(AndroidJUnit4::class)
class BleConnectionErrorScreenTest {

    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = BleConnectionErrorScreenRule()

    private val orchestrator = FakeOrchestrator(
        initialHolderState = MutableStateFlow(
            HolderSessionState.Complete.Failed(
                SessionError(FAILURE_MESSAGE, SessionErrorReason.CannotSendMessage)
            )
        )
    )
    private val analyticsLogger = FakeAnalyticsLogger()
    private val viewModel by lazy {
        BleConnectionErrorViewModel(
            analyticsLogger = analyticsLogger,
            orchestrator = orchestrator,
            dispatcher = dispatcherRule.testDispatcher
        )
    }

    private var exitCount = 0
    private var backDispatcher: OnBackPressedDispatcher? = null

    @Test
    fun `Displays the screen content`() = runTest {
        composeTestRule.run {
            render()
            assertValidUi()
        }
    }

    @Test
    fun `Preview renders screen content`() = runTest {
        composeTestRule.run {
            setContent { BleConnectionErrorPreview() }
            assertValidUi()
        }
    }

    @Test
    fun `Injected viewmodel is used by default`() = runTest {
        val factory = TestViewModelFactory(
            viewModelProviders = mapOf(BleConnectionErrorViewModel::class to { viewModel })
        )
        composeTestRule.run {
            setContent {
                CompositionLocalProvider(LocalMetroViewModelFactory provides factory) {
                    GdsTheme { BleConnectionErrorScreen() }
                }
            }
            assertTitleIsDisplayed()
            waitUntil { analyticsLogger.contains(expectedScreenEvent(FAILURE_MESSAGE)) }
        }
    }

    @Test
    fun `Displayed the screen sends an error event with the failure reason`() = runTest {
        composeTestRule.run {
            render()
            waitUntil("Did not log screen view event") {
                analyticsLogger.contains(expectedScreenEvent(FAILURE_MESSAGE))
            }
        }
    }

    @Test
    fun `Trying again starts a new session without leaving the journey`() = runTest {
        composeTestRule.run {
            render()
            performTryAgainClick()

            waitUntil { orchestrator.startCount == 1 }
            waitUntil { analyticsLogger.contains(expectedTryAgainEvent) }
        }
        assertEquals(0, orchestrator.resetCount)
        assertEquals(0, exitCount)
    }

    @Test
    fun `Cancelling resets the session and leaves the journey`() = runTest {
        composeTestRule.run {
            render()
            performCancelClick()
            assertExitedOnce()
        }
    }

    @Test
    fun `System back resets the session and leaves the journey`() = runTest {
        composeTestRule.run {
            render()
            runOnUiThread {
                backDispatcher?.onBackPressed() ?: fail("Null backPressDispatcher")
            }
            waitForIdle()
            assertExitedOnce()
        }
    }

    @Test
    @Config(qualifiers = "cy")
    fun `Displayed the screen in Welsh sends analytics in English`() = runTest {
        composeTestRule.run {
            render()
            performTryAgainClick()
            performCancelClick()

            waitUntil("Did not log events in English") {
                analyticsLogger.contains(expectedScreenEvent(FAILURE_MESSAGE)) &&
                    analyticsLogger.contains(expectedTryAgainEvent) &&
                    analyticsLogger.contains(expectedCancelEvent)
            }
        }
    }

    private fun BleConnectionErrorScreenRule.render() {
        setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            GdsTheme {
                BleConnectionErrorScreen(
                    viewModel = viewModel,
                    onExitJourney = { exitCount++ }
                )
            }
        }
        waitForIdle()
    }

    private fun BleConnectionErrorScreenRule.assertExitedOnce() {
        waitUntil("Did not exit journey") { exitCount == 1 }
        waitUntil("Did not log cancel event") {
            analyticsLogger.contains(expectedCancelEvent)
        }
        waitForIdle()
        assertEquals(1, exitCount)
        assertEquals(1, orchestrator.resetCount)
        assertEquals(0, orchestrator.cancelCount)
    }

    private companion object {
        const val FAILURE_MESSAGE = "Connection lost"
    }
}

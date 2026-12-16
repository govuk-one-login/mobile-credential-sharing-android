package uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.google.testing.junit.testparameterinjector.KotlinTestParameters.namedTestValues
import com.google.testing.junit.testparameterinjector.TestParameter
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.MetroViewModelFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestParameterInjector
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.logging.analytics.FakeAnalyticsLogger
import uk.gov.onelogin.sharing.holder.TestViewModelFactory
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorScreenTestData.expectedContinueButtonEvent
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorScreenTestData.expectedGoBackToDocumentsButtonEvent
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorScreenTestData.expectedScreenEvent
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason

@RunWith(RobolectricTestParameterInjector::class)
class BleOffHolderErrorScreenTest {

    @get:Rule
    val composeTestRule = BleOffHolderErrorScreenRule()

    val error = SessionError(
        "This is a unit test",
        SessionErrorReason.InvalidSessionDataPayload
    )
    private var initialHolderState: HolderSessionState = HolderSessionState.Complete.Failed(
        error = error
    )

    private val analyticsLogger = FakeAnalyticsLogger()

    private val orchestrator by lazy {
        FakeOrchestrator(
            initialHolderState = MutableStateFlow(initialHolderState)
        )
    }

    private val viewModel by lazy {
        BleOffHolderErrorViewModel(
            analyticsLogger = analyticsLogger,
            orchestrator = orchestrator
        )
    }

    private val viewModelFactory: MetroViewModelFactory = TestViewModelFactory(
        viewModelProviders = mapOf(
            BleOffHolderErrorViewModel::class to { viewModel }
        )
    )

    @Test
    fun `Is valid UI`(
        @TestParameter content: @Composable () -> Unit = namedTestValues(
            "Screen-level composable" to {
                Render()
            },
            "Preview composable" to {
                CompositionLocalProvider(
                    LocalMetroViewModelFactory provides viewModelFactory
                ) {
                    GdsTheme { BleOffHolderErrorScreenPreview() }
                }
            }
        )
    ) = runTest {
        composeTestRule.run {
            setContent(content)
            assertValidUi()
        }
    }

    @Test
    fun `Launching the screen sends an analytics event`() = runTest {
        composeTestRule.run {
            setContent { Render() }
            waitForIdle()

            waitUntil("Cannot find expected event!: $analyticsLogger") {
                analyticsLogger.contains(expectedScreenEvent(error))
            }
        }
    }

    @Test
    fun `Navigating continue calls vm functions`() = runTest {
        composeTestRule.run {
            setContent { Render() }
            performContinue(true)

            assertEquals(1, orchestrator.resetCount)
            assertEquals(1, orchestrator.startCount)

            waitUntil("Cannot find expected event!: $analyticsLogger") {
                analyticsLogger.contains(expectedContinueButtonEvent)
            }
        }
    }

    @Test
    fun `Navigating back to documents also sends an analytics event`() = runTest {
        composeTestRule.run {
            setContent { Render() }
            performBack(true)

            waitUntil("Cannot find expected event!: $analyticsLogger") {
                analyticsLogger.contains(expectedGoBackToDocumentsButtonEvent)
            }
        }
    }

    @Composable
    private fun Render() {
        CompositionLocalProvider(
            LocalMetroViewModelFactory provides viewModelFactory
        ) {
            GdsTheme {
                BleOffHolderErrorScreen(
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

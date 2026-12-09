package uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.contains
import uk.gov.logging.analytics.FakeAnalyticsLogger
import uk.gov.logging.api.v3.v3dot1.logger.asLegacyEvent
import uk.gov.logging.api.v3dot1.model.ViewEvent
import uk.gov.onelogin.sharing.analytics.RequiredParameterConstants.walletSharingRequiredParameters
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorScreenTestData.SCREEN_NAME
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorScreenTestData.expectedContinueButtonEvent
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorScreenTestData.expectedGoBackToDocumentsButtonEvent
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorScreenTestData.expectedScreenEvent
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason

class BleOffHolderErrorViewModelTest {

    val error = SessionError(
        "This is a unit test",
        SessionErrorReason.UnrecoverablePrerequisite()
    )
    private var sessionState: HolderSessionState = HolderSessionState.Complete.Failed(error)

    private val orchestrator by lazy {
        FakeOrchestrator(
            initialHolderState = MutableStateFlow(sessionState),
            startCount = 1
        )
    }

    private val analyticsLogger = FakeAnalyticsLogger()

    private val viewModel by lazy {
        BleOffHolderErrorViewModel(
            analyticsLogger = analyticsLogger,
            orchestrator = orchestrator
        )
    }

    @Test
    fun `on continue resets and starts orchestrator, sending analytics`() = runTest {
        viewModel.onContinue().join()

        assertEquals(1, orchestrator.startCount)
        assertEquals(1, orchestrator.resetCount)

        assertThat(
            analyticsLogger,
            contains(expectedContinueButtonEvent)
        )
    }

    @Test
    fun `on back sends analytics`() = runTest {
        viewModel.onBack().join()

        assertThat(
            analyticsLogger,
            contains(expectedGoBackToDocumentsButtonEvent)
        )
    }

    @Test
    fun `Sends a screen-level event to the analytics logger`() = runTest {
        viewModel.sendScreenEvent(SCREEN_NAME).join()

        assertThat(
            analyticsLogger,
            contains(expectedScreenEvent(error))
        )
    }

    @Test
    fun `A screen-level event without a reason occurs when session error is unavailable`() =
        runTest {
            sessionState = HolderSessionState.NotStarted
            viewModel.sendScreenEvent(SCREEN_NAME).join()

            assertThat(
                analyticsLogger,
                contains(
                    ViewEvent.Error(
                        name = SCREEN_NAME,
                        id = "39d15d7b-e43b-4a45-b0f7-8b6da1249d90",
                        endpoint = "",
                        reason = "",
                        status = "",
                        params = walletSharingRequiredParameters
                    ).asLegacyEvent()
                )
            )
        }
}

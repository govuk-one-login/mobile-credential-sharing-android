package uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.contains
import org.junit.Rule
import uk.gov.logging.analytics.FakeAnalyticsLogger
import uk.gov.onelogin.sharing.core.MainDispatcherRule
import uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection.BleConnectionErrorTestData.CANCEL_BUTTON_TEXT
import uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection.BleConnectionErrorTestData.SCREEN_NAME
import uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection.BleConnectionErrorTestData.TRY_AGAIN_BUTTON_TEXT
import uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection.BleConnectionErrorTestData.expectedCancelEvent
import uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection.BleConnectionErrorTestData.expectedScreenEvent
import uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection.BleConnectionErrorTestData.expectedTryAgainEvent
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason

class BleConnectionErrorViewModelTest {

    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    private val holderState = MutableStateFlow<HolderSessionState>(
        HolderSessionState.Complete.Failed(
            SessionError(FAILURE_MESSAGE, SessionErrorReason.CannotSendMessage)
        )
    )

    private val orchestrator = FakeOrchestrator(initialHolderState = holderState)
    private val analyticsLogger = FakeAnalyticsLogger()
    private val viewModel by lazy {
        BleConnectionErrorViewModel(
            analyticsLogger = analyticsLogger,
            orchestrator = orchestrator,
            dispatcher = dispatcherRule.testDispatcher
        )
    }

    @Test
    fun `Trying again starts a new session without resetting`() = runTest {
        viewModel.onTryAgain().join()
        assertEquals(1, orchestrator.startCount)
        assertEquals(0, orchestrator.resetCount)
        assertEquals(0, analyticsLogger.size)
    }

    @Test
    fun `Cancelling resets the session immediately without cancelling`() = runTest {
        viewModel.onCancel()
        assertEquals(1, orchestrator.resetCount)
        assertEquals(0, orchestrator.cancelCount)
        assertEquals(0, analyticsLogger.size)
    }

    @Test
    fun `Screen event includes the failures reason`() = runTest {
        viewModel.sendScreenEvent(SCREEN_NAME).join()
        assertThat(analyticsLogger, contains(expectedScreenEvent(FAILURE_MESSAGE)))
    }

    @Test
    fun `Screen event has an empty reason when the session has not failed`() = runTest {
        holderState.value = HolderSessionState.NotStarted
        viewModel.sendScreenEvent(SCREEN_NAME).join()
        assertThat(analyticsLogger, contains(expectedScreenEvent("")))
    }

    @Test
    fun `Logs the try again button event`() = runTest {
        viewModel.sendTryAgainButtonEvent(TRY_AGAIN_BUTTON_TEXT).join()
        assertThat(analyticsLogger, contains(expectedTryAgainEvent))
    }

    @Test
    fun `Logs the cancel button event`() = runTest {
        viewModel.sendTryAgainButtonEvent(CANCEL_BUTTON_TEXT).join()
        assertThat(analyticsLogger, contains(expectedCancelEvent))
    }

    private companion object {
        const val FAILURE_MESSAGE = "Connection lost"
    }
}

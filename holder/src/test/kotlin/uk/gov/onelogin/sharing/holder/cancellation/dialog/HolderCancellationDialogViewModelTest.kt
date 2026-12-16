package uk.gov.onelogin.sharing.holder.cancellation.dialog

import io.mockk.mockk
import kotlin.test.Test
import kotlinx.coroutines.test.runTest
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.contains
import org.junit.Rule
import uk.gov.logging.analytics.FakeAnalyticsLogger
import uk.gov.logging.api.v3.v3dot1.logger.asLegacyEvent
import uk.gov.logging.api.v3dot1.model.TrackEvent.Button
import uk.gov.onelogin.sharing.analytics.RequiredParameterConstants.walletSharingRequiredParameters
import uk.gov.onelogin.sharing.core.MainDispatcherRule

class HolderCancellationDialogViewModelTest {

    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    private val analyticsLogger = FakeAnalyticsLogger()
    private var stopCount = 0

    private val viewModel by lazy {
        HolderCancellationDialogViewModel(
            analyticsLogger = analyticsLogger,
            ioDispatcher = dispatcherRule.testDispatcher
        )
    }

    @Test
    fun `Stopping the check runs the supplied stop behaviour`() = runTest {
        viewModel.stopTheCheck(STOP_BUTTON_TEXT) { stopCount++ }.join()

        assertThat(stopCount, equalTo(1))
    }

    @Test
    fun `Stopping the check logs the supplied button text`() = runTest {
        viewModel.stopTheCheck(STOP_BUTTON_TEXT) { stopCount++ }.join()

        assertThat(
            analyticsLogger,
            contains(
                Button(
                    text = STOP_BUTTON_TEXT,
                    params = walletSharingRequiredParameters
                ).asLegacyEvent()
            )
        )
    }

    @Test
    fun `Continuing with the check logs the supplied button text and does not stop`() = runTest {
        viewModel.continueWithTheCheck(CONTINUE_BUTTON_TEXT).join()

        assertThat(
            analyticsLogger,
            contains(
                Button(
                    text = CONTINUE_BUTTON_TEXT,
                    params = walletSharingRequiredParameters
                ).asLegacyEvent()
            )
        )
        assertThat(stopCount, equalTo(0))
    }

    private companion object {
        const val STOP_BUTTON_TEXT = "Stop the check"
        const val CONTINUE_BUTTON_TEXT = "Continue with the check"
    }
}

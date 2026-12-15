package uk.gov.onelogin.sharing.holder.cancellation.dialog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.holder.cancellation.dialog.HolderCancellationDialogAnalyticsEvents.continueWithTheCheckButton
import uk.gov.onelogin.sharing.holder.cancellation.dialog.HolderCancellationDialogAnalyticsEvents.stopTheCheckButton
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState

class HolderCancellationDialogViewModel(
    private val orchestrator: Orchestrator.Holder,
    private val analyticsLogger: AnalyticsLogger,
    private val ioDispatcher: CoroutineContext = Dispatchers.IO
) : ViewModel() {

    fun stopTheCheck(buttonText: String): Job = viewModelScope.launch(ioDispatcher) {
        analyticsLogger.stopTheCheckButton(buttonText)
        if (orchestrator.holderSessionState.value is HolderSessionState.AwaitingUserConsent) {
            orchestrator.denyConsent()
        } else {
            orchestrator.cancel()
        }
    }

    fun continueWithTheCheck(buttonText: String): Job = viewModelScope.launch(ioDispatcher) {
        analyticsLogger.continueWithTheCheckButton(buttonText)
    }
}

package uk.gov.onelogin.sharing.holder.cancellation.dialog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import uk.gov.onelogin.sharing.holder.cancellation.dialog.HolderCancellationDialogAnalyticsEvents.continueWithTheCheckButton
import uk.gov.onelogin.sharing.holder.cancellation.dialog.HolderCancellationDialogAnalyticsEvents.stopTheCheckButton
import uk.gov.onelogin.sharing.holder.SharingViewModel
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState

class HolderCancellationDialogViewModel(
    private val sharingViewModel: SharingViewModel,
    private val ioDispatcher: CoroutineContext = Dispatchers.IO
) : ViewModel() {

    fun stopTheCheck(buttonText: String): Job = viewModelScope.launch(ioDispatcher) {
        sharingViewModel.analyticsLogger.stopTheCheckButton(buttonText)
        if (sharingViewModel.orchestrator.holderSessionState.value is HolderSessionState.AwaitingUserConsent) {
            sharingViewModel.orchestrator.denyConsent()
        } else {
            sharingViewModel.orchestrator.cancel()
        }
    }

    fun continueWithTheCheck(buttonText: String): Job = viewModelScope.launch(ioDispatcher) {
        sharingViewModel.analyticsLogger.continueWithTheCheckButton(buttonText)
    }
}

package uk.gov.onelogin.sharing.holder.error.generic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import uk.gov.onelogin.sharing.holder.error.generic.GenericHolderErrorAnalyticsEvents.genericHolderErrorScreen
import uk.gov.onelogin.sharing.holder.SharingViewModel
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState

class GenericHolderErrorViewModel(
    private val sharingViewModel: SharingViewModel
) : ViewModel() {

    fun sendScreenEvent(name: String) = viewModelScope.launch {
        val reason = (sharingViewModel.orchestrator.holderSessionState.value as? HolderSessionState.Complete.Failed)
            ?.reason ?: ""
        sharingViewModel.analyticsLogger.genericHolderErrorScreen(name, reason)
    }
}

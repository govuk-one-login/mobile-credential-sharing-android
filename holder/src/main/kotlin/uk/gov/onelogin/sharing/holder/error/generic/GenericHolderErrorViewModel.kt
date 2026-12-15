package uk.gov.onelogin.sharing.holder.error.generic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.holder.error.generic.GenericHolderErrorAnalyticsEvents.genericHolderErrorScreen
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState

class GenericHolderErrorViewModel(
    private val analyticsLogger: AnalyticsLogger,
    private val orchestrator: Orchestrator.Holder
) : ViewModel() {

    fun sendScreenEvent(name: String) = viewModelScope.launch {
        val reason = (orchestrator.holderSessionState.value as? HolderSessionState.Complete.Failed)
            ?.reason ?: ""
        analyticsLogger.genericHolderErrorScreen(name, reason)
    }
}

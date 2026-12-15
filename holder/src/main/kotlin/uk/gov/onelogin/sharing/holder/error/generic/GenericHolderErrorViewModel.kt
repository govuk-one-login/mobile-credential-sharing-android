package uk.gov.onelogin.sharing.holder.error.generic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.launch
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.core.SharingScope
import uk.gov.onelogin.sharing.holder.SharingViewModel
import uk.gov.onelogin.sharing.holder.error.generic.GenericHolderErrorAnalyticsEvents.genericHolderErrorScreen
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState

@Inject
@ContributesIntoMap(SharingScope::class, binding = binding<ViewModel>())
@ViewModelKey
class GenericHolderErrorViewModel(
    private val sharingViewModel: SharingViewModel,
    private val analyticsLogger: AnalyticsLogger
) : ViewModel() {

    fun sendScreenEvent(name: String) = viewModelScope.launch {
        val reason = (sharingViewModel.orchestrator.holderSessionState.value as? HolderSessionState.Complete.Failed)
            ?.reason ?: ""
        analyticsLogger.genericHolderErrorScreen(name, reason)
    }
}

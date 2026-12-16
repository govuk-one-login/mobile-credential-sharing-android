package uk.gov.onelogin.sharing.holder.error.generic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.launch
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.core.HolderUiScope
import uk.gov.onelogin.sharing.holder.error.generic.GenericHolderErrorAnalyticsEvents.genericHolderErrorScreen
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderPresentation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderResolution

@Inject
@ViewModelKey
@ContributesIntoMap(HolderUiScope::class, binding = binding<ViewModel>())
class GenericHolderErrorViewModel(
    private val analyticsLogger: AnalyticsLogger,
    private val orchestrator: Orchestrator.Holder
) : ViewModel() {

    fun sendScreenEvent(name: String) = viewModelScope.launch {
        val presentation = orchestrator.holderDisplayState.value.presentation
        val resolution = presentation as? HolderPresentation.Resolution
        val reason = (resolution?.outcome as? HolderResolution.Failure)?.reason.orEmpty()
        analyticsLogger.genericHolderErrorScreen(name, reason)
    }
}

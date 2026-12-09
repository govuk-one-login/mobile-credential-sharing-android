package uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.launch
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.core.HolderUiScope
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorAnalyticsEvents.bleOffHolderBack
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorAnalyticsEvents.bleOffHolderContinue
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorAnalyticsEvents.bleOffHolderErrorScreen
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState

@Inject
@ViewModelKey
@ContributesIntoMap(HolderUiScope::class, binding = binding<ViewModel>())
class BleOffHolderErrorViewModel(
    private val analyticsLogger: AnalyticsLogger,
    private val orchestrator: Orchestrator.Holder
) : ViewModel() {

    fun onContinue() = viewModelScope.launch {
        analyticsLogger.bleOffHolderContinue()
        orchestrator.reset()
        orchestrator.start()
    }

    fun onBack() = viewModelScope.launch {
        analyticsLogger.bleOffHolderBack()
        orchestrator.reset()
    }

    fun sendScreenEvent(name: String) = viewModelScope.launch {
        val reason = (orchestrator.holderSessionState.value as? HolderSessionState.Complete.Failed)
            ?.reason ?: ""
        analyticsLogger.bleOffHolderErrorScreen(name, reason)
    }
}

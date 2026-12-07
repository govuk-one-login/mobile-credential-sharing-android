package uk.gov.onelogin.sharing.holder.error

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.analytics.AnalyticsLoggerHelper.buttonEvent
import uk.gov.onelogin.sharing.core.HolderUiScope
import uk.gov.onelogin.sharing.orchestration.Orchestrator

@Inject
@ViewModelKey
@ContributesIntoMap(HolderUiScope::class, binding = binding<ViewModel>())
class ErrorScreenTemplateViewModel(
    private val analyticsLogger: AnalyticsLogger,
    private val orchestrator: Orchestrator.Holder
) : ViewModel() {

    private val _navigationEvent = MutableSharedFlow<NavigationEvent?>(replay = 1)
    val navigationEvent: SharedFlow<NavigationEvent?> = _navigationEvent
    private var exitRequested = false

    fun exit() = viewModelScope.launch {
        if (exitRequested) return@launch

        exitRequested = true
        dismiss()
        _navigationEvent.emit(NavigationEvent.ExitJourney)
    }

    internal fun dismiss() = orchestrator.dismiss()

    fun sendButtonEvent(name: String) = viewModelScope.launch {
        analyticsLogger.buttonEvent(name)
    }
}

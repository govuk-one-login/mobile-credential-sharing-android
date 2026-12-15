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
import uk.gov.onelogin.sharing.analytics.AnalyticsLoggerHelper.buttonEvent
import uk.gov.onelogin.sharing.core.SharingScope
import uk.gov.onelogin.sharing.holder.SharingViewModel

@Inject
@ContributesIntoMap(SharingScope::class, binding = binding<ViewModel>())
@ViewModelKey
class ErrorScreenTemplateViewModel(
    private val sharingViewModel: SharingViewModel
) : ViewModel() {

    private val _navigationEvent = MutableSharedFlow<NavigationEvent?>()
    val navigationEvent: SharedFlow<NavigationEvent?> = _navigationEvent

    fun exit() = viewModelScope.launch {
        sharingViewModel.orchestrator.reset()
        _navigationEvent.emit(NavigationEvent.ExitJourney)
    }

    fun sendButtonEvent(name: String) = viewModelScope.launch {
        sharingViewModel.analyticsLogger.buttonEvent(name)
    }
}

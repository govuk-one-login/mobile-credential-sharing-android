package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.core.Resettable
import uk.gov.onelogin.sharing.core.SharingScope
import uk.gov.onelogin.sharing.holder.SharingViewModel
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors.BleRestrictedAnalytics.bleRestrictedGoBackButton
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors.BleRestrictedAnalytics.bleRestrictedScreen

@Inject
@ContributesIntoMap(SharingScope::class, binding = binding<ViewModel>())
@ViewModelKey
class BleRestrictedViewModel(
    private val sharingViewModel: SharingViewModel,
    private val analyticsLogger: AnalyticsLogger,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel(),
    Resettable by sharingViewModel.orchestrator {

    fun sendScreenEvent(screenName: String): Job = viewModelScope.launch(dispatcher) {
        analyticsLogger.bleRestrictedScreen(screenName)
    }

    fun sendGoBackEvent(buttonText: String): Job = viewModelScope.launch(dispatcher) {
        analyticsLogger.bleRestrictedGoBackButton(buttonText)
    }
}

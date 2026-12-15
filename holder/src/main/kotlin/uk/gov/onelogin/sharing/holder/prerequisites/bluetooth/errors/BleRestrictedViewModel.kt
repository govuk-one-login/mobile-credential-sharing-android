package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import uk.gov.onelogin.sharing.core.Resettable
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors.BleRestrictedAnalytics.bleRestrictedGoBackButton
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors.BleRestrictedAnalytics.bleRestrictedScreen
import uk.gov.onelogin.sharing.holder.SharingViewModel

class BleRestrictedViewModel(
    private val sharingViewModel: SharingViewModel,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel(),
    Resettable by sharingViewModel.orchestrator {

    fun sendScreenEvent(screenName: String): Job = viewModelScope.launch(dispatcher) {
        sharingViewModel.analyticsLogger.bleRestrictedScreen(screenName)
    }

    fun sendGoBackEvent(buttonText: String): Job = viewModelScope.launch(dispatcher) {
        sharingViewModel.analyticsLogger.bleRestrictedGoBackButton(buttonText)
    }
}

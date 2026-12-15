package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.core.Resettable
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors.BleRestrictedAnalytics.bleRestrictedGoBackButton
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors.BleRestrictedAnalytics.bleRestrictedScreen
import uk.gov.onelogin.sharing.orchestration.Orchestrator

class BleRestrictedViewModel(
    private val analyticsLogger: AnalyticsLogger,
    private val orchestrator: Orchestrator.Holder,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel(),
    Resettable by orchestrator {

    fun sendScreenEvent(screenName: String): Job = viewModelScope.launch(dispatcher) {
        analyticsLogger.bleRestrictedScreen(screenName)
    }

    fun sendGoBackEvent(buttonText: String): Job = viewModelScope.launch(dispatcher) {
        analyticsLogger.bleRestrictedGoBackButton(buttonText)
    }
}

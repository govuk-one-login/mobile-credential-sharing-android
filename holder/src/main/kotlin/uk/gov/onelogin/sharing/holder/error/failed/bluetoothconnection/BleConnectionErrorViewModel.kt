package uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.analytics.AnalyticsLoggerHelper.buttonEvent
import uk.gov.onelogin.sharing.core.HolderUiScope
import uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection.BleConnectionErrorAnalytics.bleConnectionErrorScreen
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState

@Inject
@ContributesIntoMap(HolderUiScope::class, binding = binding<ViewModel>())
@ViewModelKey
class BleConnectionErrorViewModel(
    private val analyticsLogger: AnalyticsLogger,
    private val orchestrator: Orchestrator.Holder,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    /**
     * [Orchestrator.Holder.start] replaces the failed session and the user goes back through
     * prerequisite gate before seeing a new QR code.
     */
    fun onTryAgain() = viewModelScope.launch(dispatcher) { orchestrator.start() }

    /**
     * Call immediately before leaving the journey so nothing can navigate in between.
     */
    fun onCancel() {
        orchestrator.reset()
    }

    fun sendScreenEvent(screenName: String) = viewModelScope.launch(dispatcher) {
        val reason = (orchestrator.holderSessionState.value as? HolderSessionState.Complete.Failed)
            ?.reason.orEmpty()
        analyticsLogger.bleConnectionErrorScreen(screenName, reason)
    }

    fun sendTryAgainButtonEvent(buttonText: String) = viewModelScope.launch(dispatcher) {
        analyticsLogger.buttonEvent(buttonText)
    }

    fun sendCancelButtonEvent(buttonText: String) = viewModelScope.launch(dispatcher) {
        analyticsLogger.buttonEvent(buttonText)
    }
}

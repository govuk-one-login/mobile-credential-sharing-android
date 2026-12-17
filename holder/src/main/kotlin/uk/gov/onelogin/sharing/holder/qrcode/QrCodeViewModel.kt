package uk.gov.onelogin.sharing.holder.qrcode

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.analytics.AnalyticsLoggerHelper.buttonEvent
import uk.gov.onelogin.sharing.core.HolderUiScope
import uk.gov.onelogin.sharing.holder.qrcode.QrCodeScreenAnalytics.qrCodeScreen
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState

@Inject
@ContributesIntoMap(HolderUiScope::class, binding = binding<ViewModel>())
@ViewModelKey
class QrCodeViewModel(
    orchestrator: Orchestrator.Holder,
    private val analyticsLogger: AnalyticsLogger,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    val uiState: StateFlow<QrCodeUiState> = orchestrator
        .holderSessionState
        .map { sessionState ->
            (sessionState as? HolderSessionState.PresentingEngagement)
                ?.presentation
                ?.let(::QrCodeUiState)
                ?: QrCodeUiState()
        }
        .distinctUntilChanged()
        .flowOn(dispatcher)
        .stateIn(
            viewModelScope.plus(dispatcher),
            SharingStarted.Eagerly,
            QrCodeUiState()
        )

    private val _showScreenshotAlert = MutableStateFlow(false)

    val showScreenshotAlert: StateFlow<Boolean> = _showScreenshotAlert.asStateFlow()

    fun sendScreenEvent(screenName: String) = viewModelScope.launch(dispatcher) {
        analyticsLogger.qrCodeScreen(screenName)
    }

    fun onScreenshotTaken() {
        _showScreenshotAlert.value = true
    }

    fun onScreenshotAlertOk(buttonText: String) = viewModelScope.launch(dispatcher) {
        _showScreenshotAlert.value = false
        analyticsLogger.buttonEvent(buttonText)
    }

    fun onScreenshotAlertDismissed() {
        _showScreenshotAlert.value = false
    }
}

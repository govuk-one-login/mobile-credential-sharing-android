package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.permission

import androidx.activity.result.ActivityResultLauncher
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.core.HolderUiScope
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.permission.BluetoothPermissionDeniedAnalytics.bluetoothPermissionDeniedAllowButton
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.permission.BluetoothPermissionDeniedAnalytics.bluetoothPermissionDeniedCancelButton
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.permission.BluetoothPermissionDeniedAnalytics.bluetoothPermissionDeniedScreen
import uk.gov.onelogin.sharing.holder.prerequisites.recheckReadiness
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderPresentation
import uk.gov.onelogin.sharing.prerequisites.api.PrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.usecases.ResolvePrerequisiteAction

@Inject
@ContributesIntoMap(HolderUiScope::class, binding = binding<ViewModel>())
@ViewModelKey
class BluetoothPermissionDeniedViewModel(
    private val analyticsLogger: AnalyticsLogger,
    private val orchestrator: Orchestrator.Holder,
    private val resolver: ResolvePrerequisiteAction<HolderDisplayState>,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel(),
    ResolvePrerequisiteAction<HolderDisplayState> by resolver {

    private val _hasRecheckedPrerequisites = MutableStateFlow(false)
    val hasRecheckedPrerequisites: StateFlow<Boolean> = _hasRecheckedPrerequisites

    val isClosing: StateFlow<Boolean> = orchestrator
        .holderDisplayState
        .map { it.presentation !is HolderPresentation.Readiness }
        .distinctUntilChanged()
        .flowOn(dispatcher)
        .stateIn(
            viewModelScope.plus(dispatcher),
            SharingStarted.Eagerly,
            orchestrator.holderDisplayState.value.presentation !is HolderPresentation.Readiness
        )

    fun recheckPrerequisites(): Job = viewModelScope.launch(dispatcher) {
        _hasRecheckedPrerequisites.update { true }
        orchestrator.holderDisplayState.value.recheckReadiness()
    }

    fun requestBluetoothPermission(launcher: ActivityResultLauncher<PrerequisiteAction>) {
        resolve(launcher)
    }

    fun sendScreenEvent(screenName: String) = viewModelScope.launch(dispatcher) {
        analyticsLogger.bluetoothPermissionDeniedScreen(screenName = screenName)
    }

    fun sendAllowEvent(buttonText: String) = viewModelScope.launch(dispatcher) {
        analyticsLogger.bluetoothPermissionDeniedAllowButton(buttonText = buttonText)
    }

    fun sendCancelEvent(buttonText: String) = viewModelScope.launch(dispatcher) {
        analyticsLogger.bluetoothPermissionDeniedCancelButton(buttonText = buttonText)
    }
}

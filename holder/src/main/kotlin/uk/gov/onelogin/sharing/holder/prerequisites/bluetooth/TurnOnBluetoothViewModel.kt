package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth

import android.content.Context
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
import uk.gov.onelogin.sharing.core.SharingScope
import uk.gov.onelogin.sharing.holder.SharingViewModel
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.TurnOnBluetoothAnalytics.turnOnBluetoothButton
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.TurnOnBluetoothAnalytics.turnOnBluetoothScreen
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.prerequisites.api.PrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.usecases.ResolvePrerequisiteAction

@Inject
@ContributesIntoMap(SharingScope::class, binding = binding<ViewModel>())
@ViewModelKey
class TurnOnBluetoothViewModel(
    private val sharingViewModel: SharingViewModel,
    private val analyticsLogger: AnalyticsLogger,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel(),
    ResolvePrerequisiteAction<HolderSessionState> by sharingViewModel.resolvePrerequisiteAction {

    private val _hasRecheckedPrerequisites = MutableStateFlow(false)
    val hasRecheckedPrerequisites: StateFlow<Boolean> = _hasRecheckedPrerequisites

    val isClosing: StateFlow<Boolean> = sharingViewModel.orchestrator
        .holderSessionState
        .map { it !is HolderSessionState.Preflight }
        .distinctUntilChanged()
        .flowOn(dispatcher)
        .stateIn(
            viewModelScope.plus(dispatcher),
            SharingStarted.Eagerly,
            sharingViewModel.orchestrator.holderSessionState.value !is HolderSessionState.Preflight
        )

    fun recheckPrerequisites(): Job = viewModelScope.launch(dispatcher) {
        _hasRecheckedPrerequisites.update { true }
        (sharingViewModel.orchestrator.holderSessionState.value as? HolderSessionState.Preflight)
            ?.onComplete()
    }

    fun turnOnBluetooth(launcher: ActivityResultLauncher<PrerequisiteAction>) {
        resolve(launcher)
    }

    fun sendScreenEvent(context: Context) = viewModelScope.launch(dispatcher) {
        analyticsLogger.turnOnBluetoothScreen(context = context)
    }

    fun sendTurnOnBluetoothEvent(context: Context) = viewModelScope.launch(dispatcher) {
        analyticsLogger.turnOnBluetoothButton(context = context)
    }
}

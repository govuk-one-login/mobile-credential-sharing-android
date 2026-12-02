package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings

import androidx.activity.result.ActivityResultLauncher
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.core.HolderUiScope
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsAnalytics.bluetoothPermissionSettingsScreen
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsAnalytics.cancelAndGoBackToDocumentsButton
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsAnalytics.goToPhoneSettingsButton
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.prerequisites.api.PrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.usecases.ResolvePrerequisiteAction

@Inject
@ContributesIntoMap(HolderUiScope::class, binding = binding<ViewModel>())
@ViewModelKey
class BluetoothPermissionSettingsViewModel(
    private val analyticsLogger: AnalyticsLogger,
    private val orchestrator: Orchestrator.Holder,
    private val resolver: ResolvePrerequisiteAction<HolderSessionState>,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel(),
    ResolvePrerequisiteAction<HolderSessionState> by resolver {

    /**
     * Whether the screen has been paused since last checked. Opening device settings pauses the
     * screen; resuming is the single point where the user may have granted permissions.
     */
    private val paused = AtomicBoolean(false)

    fun onScreenPaused() {
        paused.set(true)
    }

    /**
     * Recheck prerequisites only when returning to the screen. Skips the initial resume, as
     * previous screen will have already performed checks that route here.
     */
    fun onScreenResumed(): Job? = if (paused.getAndSet(false)) {
        viewModelScope.launch(dispatcher) {
            (orchestrator.holderSessionState.value as? HolderSessionState.Preflight)
                ?.onComplete()
        }
    } else {
        null
    }

    fun goToSettings(launcher: ActivityResultLauncher<PrerequisiteAction>) {
        resolve(launcher)
    }

    fun sendScreenEvent(screenName: String) = viewModelScope.launch(dispatcher) {
        analyticsLogger.bluetoothPermissionSettingsScreen(screenName)
    }

    fun sendGoToPhoneSettingsEvent(buttonText: String) = viewModelScope.launch(dispatcher) {
        analyticsLogger.goToPhoneSettingsButton(buttonText)
    }

    fun sendCancelAndGoBackEvent(buttonText: String) = viewModelScope.launch(dispatcher) {
        analyticsLogger.cancelAndGoBackToDocumentsButton(buttonText)
    }
}

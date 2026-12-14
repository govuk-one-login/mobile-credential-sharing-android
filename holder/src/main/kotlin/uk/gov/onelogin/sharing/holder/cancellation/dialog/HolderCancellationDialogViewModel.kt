package uk.gov.onelogin.sharing.holder.cancellation.dialog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.core.HolderUiScope
import uk.gov.onelogin.sharing.holder.cancellation.dialog.HolderCancellationDialogAnalyticsEvents.continueWithTheCheckButton
import uk.gov.onelogin.sharing.holder.cancellation.dialog.HolderCancellationDialogAnalyticsEvents.stopTheCheckButton

@Inject
@ContributesIntoMap(HolderUiScope::class, binding = binding<ViewModel>())
@ViewModelKey
class HolderCancellationDialogViewModel(
    private val analyticsLogger: AnalyticsLogger,
    private val ioDispatcher: CoroutineContext = Dispatchers.IO
) : ViewModel() {

    /**
     * Logs the button press, then runs [stopTheCheck].
     *
     * @param buttonText The English button text, for analytics.
     * @param stopTheCheck Decides how the check is stopped. Supplied by the caller because it
     * depends on the running journey rather than on anything in the dependency graph.
     */
    fun stopTheCheck(buttonText: String, stopTheCheck: suspend () -> Unit): Job =
        viewModelScope.launch(ioDispatcher) {
            analyticsLogger.stopTheCheckButton(buttonText)
            stopTheCheck()
        }

    fun continueWithTheCheck(buttonText: String): Job = viewModelScope.launch(ioDispatcher) {
        analyticsLogger.continueWithTheCheckButton(buttonText)
    }
}

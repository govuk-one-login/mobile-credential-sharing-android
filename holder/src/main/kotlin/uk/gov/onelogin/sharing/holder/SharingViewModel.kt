package uk.gov.onelogin.sharing.holder

import android.content.Context
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.navigation.NavHostController
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.core.HolderUiScope
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.prerequisites.api.usecases.ResolvePrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.usecases.RetryPrerequisitesNavigator

/**
 * Shared [ViewModel] for the whole share credential journey.
 *
 * Owns the dependencies of the holder journey; every screen level ViewModel reaches them through
 * this class rather than being given them directly.
 *
 * @param orchestrator Drives the holder session.
 * @param analyticsLogger Logs analytics events.
 * @param resolvePrerequisiteAction Resolves missing prerequisites, for example by launching
 * permission requests.
 * @param retryPrerequisitesNavigator Emits navigation events after prerequisites are rechecked.
 */
@Inject
@SingleIn(HolderUiScope::class)
class SharingViewModel(
    val orchestrator: Orchestrator.Holder,
    val analyticsLogger: AnalyticsLogger,
    val resolvePrerequisiteAction: ResolvePrerequisiteAction<HolderSessionState>,
    val retryPrerequisitesNavigator: RetryPrerequisitesNavigator<HolderSessionState>
) : ViewModel() {
}

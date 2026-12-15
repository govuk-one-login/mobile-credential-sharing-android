package uk.gov.onelogin.sharing.holder

import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.prerequisites.api.usecases.ResolvePrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.usecases.RetryPrerequisitesNavigator

/**
 * The dependencies required to construct the ViewModels of the holder journey.
 *
 * These are supplied to
 * [HolderRoutes.configureHolderRoutes][HolderRoutes.configureHolderRoutes], which hands them to
 * each route's ViewModel factory.
 *
 * @param analyticsLogger Logs analytics events.
 * @param orchestrator Drives the holder session.
 * @param resolvePrerequisiteAction Resolves missing prerequisites, for example by launching
 * permission requests.
 * @param retryPrerequisitesNavigator Emits navigation events after prerequisites are rechecked.
 */
class HolderDependencies(
    val analyticsLogger: AnalyticsLogger,
    val orchestrator: Orchestrator.Holder,
    val resolvePrerequisiteAction: ResolvePrerequisiteAction<HolderSessionState>,
    val retryPrerequisitesNavigator: RetryPrerequisitesNavigator<HolderSessionState>
)

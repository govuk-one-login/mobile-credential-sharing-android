package uk.gov.onelogin.sharing.orchestration.holder.prerequisites.usecases

import androidx.activity.result.ActivityResultLauncher
import dev.zacsweers.metro.ContributesBinding
import uk.gov.logging.api.v3.Logger
import uk.gov.onelogin.sharing.core.HolderUiScope
import uk.gov.onelogin.sharing.core.logger.logTag
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderCancellation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderPresentation
import uk.gov.onelogin.sharing.prerequisites.api.MissingPrerequisite
import uk.gov.onelogin.sharing.prerequisites.api.PrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.permissions.PermissionChecker
import uk.gov.onelogin.sharing.prerequisites.api.usecases.ResolvePrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.usecases.ResolvePrerequisiteAction.LogMessages.launchActionMessage

@ContributesBinding(HolderUiScope::class)
class ResolveHolderPrerequisiteAction(
    private val orchestrator: Orchestrator.Holder,
    private val permissionChecker: PermissionChecker,
    private val logger: Logger
) : ResolvePrerequisiteAction<HolderDisplayState> {

    override fun resolve(launcher: ActivityResultLauncher<PrerequisiteAction>) {
        val display = orchestrator.holderDisplayState.value
        if (display.cancellation == HolderCancellation.Blocked) return

        (display.presentation as? HolderPresentation.Readiness)
            ?.missingPrerequisites
            ?.mapNotNull(MissingPrerequisite::getAction)
            ?.let { actions ->
                if (actions.isNotEmpty() && actions.all {
                        it is PrerequisiteAction.RequestPermissions
                    }
                ) {
                    actions.mapNotNull { it as? PrerequisiteAction.RequestPermissions }
                        .reduce(PrerequisiteAction.RequestPermissions::plus)
                } else {
                    actions.firstOrNull()
                }
            }?.let { action ->
                if (action is PrerequisiteAction.RequestPermissions) {
                    permissionChecker.markAsRequested(action.permissions)
                }
                launcher.launch(action)
                logger.debug(
                    logTag,
                    launchActionMessage(action)
                )
            }
    }
}

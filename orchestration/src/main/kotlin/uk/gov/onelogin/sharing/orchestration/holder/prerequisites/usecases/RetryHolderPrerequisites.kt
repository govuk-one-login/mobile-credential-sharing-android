package uk.gov.onelogin.sharing.orchestration.holder.prerequisites.usecases

import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import uk.gov.logging.api.v3.Logger
import uk.gov.onelogin.sharing.core.HolderUiScope
import uk.gov.onelogin.sharing.core.logger.logTag
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderPresentation
import uk.gov.onelogin.sharing.prerequisites.api.MissingPrerequisite
import uk.gov.onelogin.sharing.prerequisites.api.usecases.RetryPrerequisitesNavigator
import uk.gov.onelogin.sharing.prerequisites.api.usecases.RetryPrerequisitesNavigator.LogMessages.updateNavigationEvent
import uk.gov.onelogin.sharing.prerequisites.api.usecases.RetryPrerequisitesNavigator.NavigationEvent

@ContributesBinding(HolderUiScope::class)
class RetryHolderPrerequisites(orchestrator: Orchestrator.Holder, private val logger: Logger) :
    RetryPrerequisitesNavigator<HolderDisplayState> {
    override val events: Flow<NavigationEvent> =
        orchestrator.holderDisplayState
            .mapNotNull { state ->
                when (val presentation = state.presentation) {
                    is HolderPresentation.Engagement ->
                        NavigationEvent.PassedPrerequisites

                    is HolderPresentation.Readiness -> {
                        if (presentation.missingPrerequisites.none(
                                MissingPrerequisite::isRecoverable
                            )
                        ) {
                            NavigationEvent.UnrecoverableError
                        } else {
                            null
                        }
                    }

                    else -> null
                }.also {
                    logger.debug(
                        logTag,
                        updateNavigationEvent(it)
                    )
                }
            }
}

package uk.gov.onelogin.sharing.holder.prerequisites

import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderCancellation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderPresentation

internal fun HolderDisplayState.recheckReadiness() {
    if (cancellation == HolderCancellation.Blocked) return

    (presentation as? HolderPresentation.Readiness)?.onComplete()
}

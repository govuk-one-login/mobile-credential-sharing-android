package uk.gov.onelogin.sharing.orchestration.holder.session

import kotlinx.coroutines.CoroutineScope
import uk.gov.onelogin.sharing.core.Completable
import uk.gov.onelogin.sharing.orchestration.session.StateContainer

/**
 * Abstraction for containing high-level information about the current position in the User journey
 * for sharing digital credentials with verifying devices.
 */
interface HolderSession :
    Completable,
    StateContainer.Complete<HolderSessionState> {
    val sessionContext: HolderSessionContext

    // The Orchestrator serialises access to these attempt-bound resources.
    val work: CoroutineScope
    var ending: HolderSessionState.Complete?
    var transportRequested: Boolean
    var consentInFlight: Boolean

    fun attachWork(parent: CoroutineScope)

    fun updateSessionContext(update: (HolderSessionContext) -> HolderSessionContext)
}

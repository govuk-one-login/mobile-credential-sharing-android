package uk.gov.onelogin.sharing.orchestration

import android.Manifest
import kotlinx.coroutines.flow.StateFlow
import uk.gov.onelogin.sharing.core.Resettable
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderDisplayState
import uk.gov.onelogin.sharing.orchestration.verifier.session.VerifierSessionState
import uk.gov.onelogin.sharing.prerequisites.api.permissions.BluetoothPermissions.getBluetoothPermissions

/**
 * Implements [Resettable] for clearing internal state, such as the session state machines.
 */
interface Orchestrator : Resettable {
    /**
     * Begins the User journey.
     */
    fun start()

    /** Requests cancellation of the active share or verification. */
    fun cancel()

    /**
     * Use [cancel] when the user cancels sharing and the UI needs the result.
     * Use [stop] when leaving the Holder flow and clearing its display state.
     */
    interface Holder : Orchestrator {
        /** The current Holder presentation, including a result retained after Session teardown. */
        val holderDisplayState: StateFlow<HolderDisplayState>

        /** Clears any retained result and starts teardown if a Session is still active. */
        fun stop()

        suspend fun confirmConsent()

        suspend fun denyConsent()

        companion object {
            const val JOURNEY_NAME: String = "holder"
        }
    }

    interface Verifier : Orchestrator {
        val verifierSessionState: StateFlow<VerifierSessionState>

        suspend fun processQrCode(qrCode: String?)

        companion object {
            const val JOURNEY_NAME: String = "verifier"
            val requiredPermissions = getBluetoothPermissions() + Manifest.permission.CAMERA
        }
    }

    /**
     * Property bag object containing logging messages common to [Orchestrator] implementations.
     */
    data object LogMessages {
        const val START_ORCHESTRATION_ERROR: String = "Cannot start orchestration"
        const val START_ORCHESTRATION_SUCCESS: String = "start orchestration"
        const val CANNOT_TRANSITION_TO_STATE: String = "Cannot transition " +
            "from current state: %s to state: %s"
        const val TRANSITION_SUCCESSFUL_TO_STATE: String = "Transition successful to state:"

        fun completedPrerequisiteChecks(journey: String, response: Any?): String =
            "Performed $journey prerequisite checks: $response"

        fun createSessionResetMessage(journey: String): String =
            "Cleared Orchestrator $journey session"

        fun recreateSessionOnStartMessage(journey: String): String =
            "Starting an Orchestrator $journey session after completing the previous journey"
    }
}

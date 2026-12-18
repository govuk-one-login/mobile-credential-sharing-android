package uk.gov.onelogin.sharing.orchestration.verifier.session

import kotlin.reflect.KClass
import kotlin.time.Duration
import uk.gov.onelogin.sharing.core.Completable
import uk.gov.onelogin.sharing.core.UserCancellable
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceResponse.DeviceResponse
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.prerequisites.api.MissingPrerequisite
import uk.gov.onelogin.sharing.verification.format.document.VerifiableDocument

/**
 * Represents a digital credential verification journey's state for validating another device's
 * digital credentials.
 */
sealed class VerifierSessionState :
    Completable,
    UserCancellable {

    override fun isComplete(): Boolean = this is Complete

    override fun userCanCancel(): Boolean = this::class in listOf(
        Preflight::class,
        ReadyToScan::class,
        Connecting::class,
        Verifying::class,
        ProcessingEngagement::class
    )

    override fun shouldConfirmCancellation(): Boolean = this::class in listOf(
        Connecting::class,
        Verifying::class
    )

    override fun hideCloseButton(): Boolean =
        this::class in emptyList<KClass<out VerifierSessionState>>()

    /**
     * Null-value object declaring that a User hasn't started a digital credential verification
     * journey yet.
     */
    data object NotStarted : VerifierSessionState()

    /**
     * State for when a User is ensuring all necessary steps to perform a digital credential
     * verification journey are complete.
     *
     * @param missingPrerequisites The list of permissions required to perform the journey in it's
     * entirety.
     * @param onComplete The behaviour to call after a User action. Usually, this means performing
     * preflight checks again. Defaults to `{}`, meaning no additional behaviour occurs.
     */
    data class Preflight(
        val missingPrerequisites: List<MissingPrerequisite>,
        val onComplete: () -> Unit = {}
    ) : VerifierSessionState(),
        Iterable<MissingPrerequisite> by missingPrerequisites

    /**
     * The User's completed the [Preflight] validations, so the device is ready to
     * scan a holder device's QR code.
     */
    data object ReadyToScan : VerifierSessionState()

    /**
     * State for processing the engagement data from a scanned QR code. Transitions to [Connecting]
     * once successfully processed.
     */
    data object ProcessingEngagement : VerifierSessionState()

    /**
     * State for when the Android-powered device is connecting with another device via BlueTooth LE.
     *
     * Transfers [uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.SessionEstablishment]
     * data between devices.
     */
    data object Connecting : VerifierSessionState()

    /**
     * State for validating the successfully handled Session engagement data.
     */
    data object Verifying : VerifierSessionState()

    /**
     * State for when a User has finished a digital credential verification journey.
     */

    data object TerminatingSession : VerifierSessionState()

    sealed class Complete(val reason: String) : VerifierSessionState() {
        /**
         * The User has completed a digital credential verification journey without un-resolvable
         * errors occurring.
         *
         * @param data The verified response from the holder device.
         * @param transferDuration How long the data transfer took, from sending the request until
         * the full response arrived. `null` when it wasn't measured.
         */
        data class Success(val data: DeviceResponse, val transferDuration: Duration? = null) :
            Complete("Successful journey"),
            Iterable<VerifiableDocument.WithPresentation> by data {
            val size: Int = data.documents!!.size
            operator fun get(index: Int): VerifiableDocument.WithPresentation =
                data.documents!![index]
        }

        /**
         * The User cannot complete a digital credential verification journey due to encountering
         * an unresolvable error.
         */
        data class Failed(val error: SessionError) : Complete(error.message)

        /**
         * The User has chosen to stop a partially completed digital credential verification
         * journey.
         */
        data object Cancelled : Complete("Journey cancelled by User")
    }
}

package uk.gov.onelogin.sharing.orchestration.holder.presentation

import uk.gov.onelogin.sharing.orchestration.exceptions.BluetoothDisconnectedException
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.SuccessReason
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason

/** Maps the initial Session phase or a completed outcome to a display value. */
fun HolderSessionState.toHolderDisplayState(): HolderDisplayState {
    val presentation = when (this) {
        is HolderSessionState.Preflight ->
            HolderPresentation.Readiness(missingPrerequisites, enableBluetoothDenied, onComplete)

        is HolderSessionState.PresentingEngagement -> HolderPresentation.Engagement(presentation)

        is HolderSessionState.ProcessingEstablishment -> HolderPresentation.Progress(presentation)

        is HolderSessionState.ProcessingResponse -> HolderPresentation.Progress(presentation)

        is HolderSessionState.AwaitingVerifierResolution -> HolderPresentation.Progress(
            presentation
        )

        is HolderSessionState.AwaitingUserConsent -> HolderPresentation.Consent(presentation)

        is HolderSessionState.Complete.Success -> HolderPresentation.Resolution(
            when (successReason) {
                SuccessReason.Approved -> HolderResolution.Approved
                SuccessReason.Denied -> HolderResolution.Denied
                SuccessReason.UnfulfillableRequest -> HolderResolution.UnfulfillableRequest
            }
        )

        is HolderSessionState.Complete.Failed -> HolderPresentation.Resolution(
            HolderResolution.Failure(
                kind = when {
                    isUnrecoverableBluetoothPrerequisite() -> HolderFailureKind.BluetoothRestricted

                    (sessionReason as? SessionErrorReason.UnrecoverableThrowable)
                        ?.exception is BluetoothDisconnectedException ->
                        HolderFailureKind.BluetoothDisconnected

                    else -> HolderFailureKind.Generic
                },
                reason = reason
            )
        )

        HolderSessionState.Complete.Cancelled -> HolderPresentation.Resolution(
            HolderResolution.Cancelled
        )

        HolderSessionState.NotStarted,
        HolderSessionState.ReadyToPresent,
        HolderSessionState.SendingTermination,
        HolderSessionState.Complete.Expired -> HolderPresentation.Idle
    }
    return if (this is HolderSessionState.SendingTermination) {
        HolderDisplayState(presentation, HolderCancellation.Blocked)
    } else {
        presentation.displayState()
    }
}

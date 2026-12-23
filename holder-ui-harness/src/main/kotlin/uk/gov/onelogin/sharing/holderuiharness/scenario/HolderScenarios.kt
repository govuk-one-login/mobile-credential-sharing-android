package uk.gov.onelogin.sharing.holderuiharness.scenario

import uk.gov.onelogin.sharing.orchestration.exceptions.BluetoothDisconnectedException
import uk.gov.onelogin.sharing.orchestration.holder.session.ConsentAttribute
import uk.gov.onelogin.sharing.orchestration.holder.session.ConsentDocument
import uk.gov.onelogin.sharing.orchestration.holder.session.ConsentNamespace
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs
import uk.gov.onelogin.sharing.orchestration.session.SessionError

/**
 * The catalogue of scripted Holder journeys.
 *
 * Add a scenario here whenever a new [HolderSessionState] or Holder screen is introduced. The `id`
 * values are used by automation, so don't rename them.
 */
internal object HolderScenarios {
    private const val ISO_NAMESPACE = "org.iso.18013.5.1"

    private val consentState: HolderSessionState.AwaitingUserConsent =
        HolderSessionStateStubs.awaitingUserConsentStub.let {
            it as HolderSessionState.AwaitingUserConsent
        }.let { stub ->
            stub.copy(
                presentation = stub.presentation.copy(
                    documents = listOf(
                        ConsentDocument(
                            docType = "org.iso.18013.5.1.mDL",
                            namespaces = listOf(
                                ConsentNamespace(
                                    nameSpace = ISO_NAMESPACE,
                                    attributes = listOf(
                                        "family_name",
                                        "given_name",
                                        "birth_date",
                                        "portrait"
                                    ).map { ConsentAttribute(it, false, ISO_NAMESPACE) }
                                )
                            )
                        )
                    )
                )
            )
        }

    private val sharingJourneyEnd: List<HolderSessionState> = listOf(
        HolderSessionState.ProcessingResponse(),
        HolderSessionState.AwaitingVerifierResolution(),
        Complete.Success(Complete.SuccessReason.Approved)
    )

    private fun static(id: String, title: String, description: String, state: HolderSessionState) =
        HolderScenario(id, title, description, onStart = { listOf(state) })

    val all: List<HolderScenario> = listOf(
        // Start
        static(
            "notStarted",
            "Starting spinner",
            "The spinner shown before the first state arrives.",
            HolderSessionState.NotStarted
        ),
        // Pre-requisites
        static(
            "getReady",
            "Get ready to share",
            "Preflight with nothing specific missing.",
            HolderSessionState.Preflight(emptyList())
        ),
        static(
            "turnOnBluetooth",
            "Turn on Bluetooth",
            "Bluetooth is off. The button opens the system enable dialog.",
            HolderSessionStateStubs.preflightWithoutBluetooth
        ),
        static(
            "bleDenied",
            "Bluetooth enable denied",
            "The User declined to turn Bluetooth on. The close button is hidden.",
            HolderSessionStateStubs.preflightBluetoothEnableDenied
        ),
        static(
            "permissionDenied",
            "Bluetooth permission denied",
            "Permission was denied once. The button opens the system permission dialog.",
            HolderSessionStateStubs.preflightBluetoothPermissionDenied
        ),
        static(
            "permissionSettings",
            "Bluetooth permission in settings",
            "Permission was denied permanently. The button opens the app settings.",
            HolderSessionStateStubs.preflightBluetoothPermissionPermanentlyDenied
        ),
        static(
            "bleRestricted",
            "Bluetooth restricted",
            "Bluetooth is blocked by the device. The User cannot recover in the app.",
            HolderSessionStateStubs.restrictedBluetoothFailure
        ),
        HolderScenario(
            id = "preflightRecovery",
            title = "Prerequisite recovery chain",
            description = "Permission denied, then Bluetooth off, then the QR code. Each step " +
                "advances when the prerequisite check completes.",
            onStart = { emit ->
                val qr = HolderSessionStateStubs.presentingEngagementStub
                val turnOn = HolderSessionStateStubs.preflightWithoutBluetooth.copy(
                    onComplete = { emit(qr) }
                )
                listOf(
                    HolderSessionStateStubs.preflightBluetoothPermissionDenied.copy(
                        onComplete = { emit(turnOn) }
                    )
                )
            }
        ),
        // Engagement
        static(
            "qrCode",
            "QR code",
            "The engagement screen. Close ends the journey.",
            HolderSessionStateStubs.presentingEngagementStub
        ),
        static(
            "qrCodeExpired",
            "QR code hidden",
            "The QR code is hidden during the renewal grace window.",
            HolderSessionStateStubs.presentingHiddenEngagementStub
        ),
        HolderScenario(
            id = "engagementToConsent",
            title = "QR code to consent",
            description = "QR code, then getting details, then consent. Steps advance on a timer.",
            onStart = {
                listOf(
                    HolderSessionStateStubs.presentingEngagementStub,
                    HolderSessionState.ProcessingEstablishment(),
                    consentState
                )
            }
        ),
        // Loading
        static(
            "loadingGettingDetails",
            "Loading: getting details",
            "Cancellable. Close shows the confirmation dialog.",
            HolderSessionState.ProcessingEstablishment()
        ),
        static(
            "loadingSharing",
            "Loading: sharing details",
            "Not cancellable. No close button and system back is ignored.",
            HolderSessionState.ProcessingResponse()
        ),
        // Consent
        HolderScenario(
            id = "consent",
            title = "Consent",
            description = "Agree moves through sharing to the awaiting verifier screen. " +
                "Decline ends the journey on the denied screen.",
            onStart = { listOf(consentState) },
            onConfirmConsent = sharingJourneyEnd
        ),
        // Results
        static(
            "awaitingVerifier",
            "Awaiting verifier",
            "Shown after approval while the Verifier closes the session.",
            Complete.Success(Complete.SuccessReason.Approved)
        ),
        static(
            "denied",
            "Success after decline",
            "Shown after the User declined to share.",
            Complete.Success(Complete.SuccessReason.Denied)
        ),
        static(
            "unfulfillable",
            "Unfulfillable request",
            "The Verifier asked for something the credential cannot supply.",
            Complete.Success(Complete.SuccessReason.UnfulfillableRequest)
        ),
        static(
            "genericError",
            "Generic error",
            "An unrecoverable failure with no specific handling.",
            HolderSessionStateStubs.userJourneyFailure
        ),
        static(
            "btDisconnected",
            "Bluetooth disconnected",
            "The connection dropped during the journey.",
            Complete.Failed(
                SessionError(
                    "Bluetooth disconnected",
                    BluetoothDisconnectedException(
                        message = "Bluetooth disconnected",
                        cause = Exception("Simulated by the harness")
                    )
                )
            )
        ),
        static(
            "cancelled",
            "Cancelled",
            "The cancellation screen.",
            Complete.Cancelled
        )
    )

    fun find(id: String?): HolderScenario? = all.firstOrNull { it.id == id }
}

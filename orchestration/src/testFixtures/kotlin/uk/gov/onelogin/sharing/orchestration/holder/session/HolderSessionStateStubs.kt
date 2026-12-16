package uk.gov.onelogin.sharing.orchestration.holder.session

import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothStateException
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothTransportError
import uk.gov.onelogin.sharing.cryptoService.DeviceRequestStub.deviceRequestStub
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorStubs
import uk.gov.onelogin.sharing.prerequisites.api.state.BluetoothState
import uk.gov.onelogin.sharing.prerequisites.impl.MissingPrerequisites

object HolderSessionStateStubs {
    val userCancellation: HolderSessionState = HolderSessionState.Complete.Cancelled
    val userJourneyFailure: HolderSessionState =
        HolderSessionState.Complete.Failed(SessionErrorStubs.dummySessionError)
    val preflightEmptyPermissions: HolderSessionState = HolderSessionState.Preflight(emptyList())
    fun preflightWithBluetooth(state: BluetoothState) = HolderSessionState.Preflight(
        missingPrerequisites = listOf(MissingPrerequisites.Bluetooth(state))
    )
    val preflightWithoutBluetooth: HolderSessionState.Preflight = preflightWithBluetooth(
        BluetoothState.PoweredOff
    )
    val restrictedBluetoothFailure: HolderSessionState = HolderSessionState.Complete.Failed(
        SessionError(
            "Device cannot perform journey",
            SessionErrorReason.UnrecoverablePrerequisite(
                MissingPrerequisites.Bluetooth(BluetoothState.Restricted)
            )
        )
    )
    val bluetoothOffFailure: HolderSessionState = HolderSessionState.Complete.Failed(
        SessionError(
            "Device cannot perform journey",
            SessionErrorReason.InvalidBluetoothState(
                PeripheralBluetoothStateException(
                    PeripheralBluetoothTransportError.BLUETOOTH_TURNED_OFF
                )
            )
        )
    )
    val preflightBluetoothPermissionDenied: HolderSessionState.Preflight = preflightWithBluetooth(
        BluetoothState.PermissionNotGranted
    )
    val preflightBluetoothEnableDenied: HolderSessionState.Preflight =
        preflightWithoutBluetooth.copy(enableBluetoothDenied = true)

    val preflightBluetoothPermissionPermanentlyDenied: HolderSessionState.Preflight =
        preflightWithBluetooth(BluetoothState.PermissionDeniedPermanently)

    val successStub: HolderSessionState = HolderSessionState.Complete.Success()

    val consentPresentationStub: ConsentPresentation = ConsentPresentation(
        documents = emptyList(),
        organizationName = "Example Organisation",
        privacyPolicyUrl = "https://gov.uk/"
    )

    val awaitingUserConsentStub: HolderSessionState = HolderSessionState.AwaitingUserConsent(
        request = deviceRequestStub,
        presentation = consentPresentationStub
    )

    val engagementPresentationStub: EngagementPresentation = EngagementPresentation(
        qrPayload = "QR code",
        cancelRequiresConfirmation = false
    )

    val hiddenEngagementPresentationStub: EngagementPresentation =
        engagementPresentationStub.withoutQr()

    val presentingEngagementStub: HolderSessionState =
        HolderSessionState.PresentingEngagement(engagementPresentationStub)

    val presentingHiddenEngagementStub: HolderSessionState =
        HolderSessionState.PresentingEngagement(hiddenEngagementPresentationStub)
}

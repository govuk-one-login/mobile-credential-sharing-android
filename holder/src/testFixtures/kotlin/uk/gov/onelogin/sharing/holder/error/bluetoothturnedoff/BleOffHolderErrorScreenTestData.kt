package uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff

import uk.gov.logging.api.v3.v3dot1.logger.asLegacyEvent
import uk.gov.logging.api.v3dot1.model.TrackEvent
import uk.gov.logging.api.v3dot1.model.ViewEvent
import uk.gov.onelogin.sharing.analytics.RequiredParameterConstants.walletSharingRequiredParameters
import uk.gov.onelogin.sharing.orchestration.session.SessionError

object BleOffHolderErrorScreenTestData {
    const val BUTTON_TEXT = "Cancel and go back to documents"
    val expectedGoBackToDocumentsButtonEvent = TrackEvent.Button(
        text = BUTTON_TEXT,
        params = walletSharingRequiredParameters
    ).asLegacyEvent()

    const val CONTINUE_BUTTON_TEXT = "Continue"

    val expectedContinueButtonEvent = TrackEvent.Button(
        text = CONTINUE_BUTTON_TEXT,
        params = walletSharingRequiredParameters
    ).asLegacyEvent()

    const val SCREEN_NAME = "Bluetooth is turned off"

    fun expectedScreenEvent(reason: SessionError) = ViewEvent.Error(
        name = SCREEN_NAME,
        id = "39d15d7b-e43b-4a45-b0f7-8b6da1249d90",
        endpoint = "",
        reason = reason.message,
        status = "",
        params = walletSharingRequiredParameters
    ).asLegacyEvent()
}

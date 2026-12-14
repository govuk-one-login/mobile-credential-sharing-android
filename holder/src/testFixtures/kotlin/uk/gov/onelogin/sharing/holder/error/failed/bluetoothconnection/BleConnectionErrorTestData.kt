package uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection

import uk.gov.logging.api.v3.v3dot1.logger.asLegacyEvent
import uk.gov.logging.api.v3dot1.model.TrackEvent.Button
import uk.gov.logging.api.v3dot1.model.ViewEvent.Error
import uk.gov.onelogin.sharing.analytics.RequiredParameterConstants.walletSharingRequiredParameters

object BleConnectionErrorTestData {
    const val SCREEN_NAME = "Problem with your Bluetooth connection"
    const val SCREEN_ID = "c70e0a2f-7818-4561-b41a-7dc8528856ae"
    const val TRY_AGAIN_BUTTON_TEXT = "Try again with a new QR code"
    const val CANCEL_BUTTON_TEXT = "Cancel and go back to documents"

    fun expectedScreenEvent(reason: String) = Error(
        name = SCREEN_NAME,
        id = SCREEN_ID,
        endpoint = "",
        reason = reason,
        status = "",
        params = walletSharingRequiredParameters
    ).asLegacyEvent()

    val expectedTryAgainEvent
        get() = Button(
            text = TRY_AGAIN_BUTTON_TEXT,
            params = walletSharingRequiredParameters
        ).asLegacyEvent()

    val expectedCancelEvent
        get() = Button(
            text = CANCEL_BUTTON_TEXT,
            params = walletSharingRequiredParameters
        ).asLegacyEvent()
}

package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings

import uk.gov.logging.api.v3.v3dot1.logger.asLegacyEvent
import uk.gov.logging.api.v3dot1.model.TrackEvent.Button
import uk.gov.logging.api.v3dot1.model.ViewEvent.Screen
import uk.gov.onelogin.sharing.analytics.RequiredParameterConstants.walletSharingRequiredParameters

object BluetoothPermissionSettingsTestData {
    const val SCREEN_NAME = "Allow connection to nearby devices in phone settings"
    const val SCREEN_ID = "9b4d6c72-2af5-4f9a-aadd-e9ac3ad1ccb8"
    const val GO_TO_SETTINGS_BUTTON_TEXT = "Go to phone settings"
    const val CANCEL_BUTTON_TEXT = "Cancel and go back to documents"

    val expectedScreenEvent
        get() = Screen(
            name = SCREEN_NAME,
            id = SCREEN_ID,
            params = walletSharingRequiredParameters
        ).asLegacyEvent()

    val expectedGoToSettingsEvent
        get() = Button(
            text = GO_TO_SETTINGS_BUTTON_TEXT,
            params = walletSharingRequiredParameters
        ).asLegacyEvent()

    val expectedCancelEvent
        get() = Button(
            text = CANCEL_BUTTON_TEXT,
            params = walletSharingRequiredParameters
        ).asLegacyEvent()
}

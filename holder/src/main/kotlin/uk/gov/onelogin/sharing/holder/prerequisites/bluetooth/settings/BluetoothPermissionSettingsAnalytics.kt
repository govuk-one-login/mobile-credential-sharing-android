package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings

import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.analytics.AnalyticsLoggerHelper.buttonEvent
import uk.gov.onelogin.sharing.analytics.AnalyticsLoggerHelper.screenEvent

internal object BluetoothPermissionSettingsAnalytics {
    internal fun AnalyticsLogger.bluetoothPermissionSettingsScreen(name: String) = screenEvent(
        title = name,
        id = "9b4d6c72-2af5-4f9a-aadd-e9ac3ad1ccb8"
    )

    internal fun AnalyticsLogger.goToPhoneSettingsButton(text: String) = buttonEvent(text = text)
    internal fun AnalyticsLogger.cancelAndGoBackToDocumentsButton(text: String) = buttonEvent(text)
}

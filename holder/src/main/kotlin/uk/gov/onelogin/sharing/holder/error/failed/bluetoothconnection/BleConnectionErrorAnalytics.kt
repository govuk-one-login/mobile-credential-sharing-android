package uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection

import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.analytics.AnalyticsLoggerHelper.errorScreenEvent

internal object BleConnectionErrorAnalytics {
    internal fun AnalyticsLogger.bleConnectionErrorScreen(name: String, reason: String) =
        errorScreenEvent(
            name = name,
            id = "c70e0a2f-7818-4561-b41a-7dc8528856ae",
            reason = reason
        )
}

package uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff

import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.analytics.AnalyticsLoggerHelper.errorScreenEvent

internal object BleOffHolderErrorAnalyticsEvents {
    internal fun AnalyticsLogger.bleOffHolderErrorScreen(name: String, reason: String) =
        errorScreenEvent(
            name = name,
            id = "",
            reason = reason
        )
}

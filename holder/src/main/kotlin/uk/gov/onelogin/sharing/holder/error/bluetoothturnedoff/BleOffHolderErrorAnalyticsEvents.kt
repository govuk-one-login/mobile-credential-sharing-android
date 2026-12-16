package uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff

import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.analytics.AnalyticsLoggerHelper.buttonEvent
import uk.gov.onelogin.sharing.analytics.AnalyticsLoggerHelper.errorScreenEvent

internal object BleOffHolderErrorAnalyticsEvents {
    internal fun AnalyticsLogger.bleOffHolderErrorScreen(name: String, reason: String) =
        errorScreenEvent(
            name = name,
            id = "39d15d7b-e43b-4a45-b0f7-8b6da1249d90",
            reason = reason
        )

    internal fun AnalyticsLogger.bleOffHolderContinue() = buttonEvent(
        text = "Continue"
    )

    internal fun AnalyticsLogger.bleOffHolderBack() = buttonEvent(
        text = "Cancel and go back to documents"
    )
}

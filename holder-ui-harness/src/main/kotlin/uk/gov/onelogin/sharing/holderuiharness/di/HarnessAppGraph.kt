package uk.gov.onelogin.sharing.holderuiharness.di

import android.content.Context
import dev.zacsweers.metro.createGraphFactory
import uk.gov.logging.api.v3.Logger
import uk.gov.logging.impl.v3.LogcatLogger
import uk.gov.logging.impl.v3.MultiLogger
import uk.gov.onelogin.sharing.analytics.SystemAnalyticsLogger
import uk.gov.onelogin.sharing.prerequisites.api.permissions.PermissionChecker
import uk.gov.onelogin.sharing.sdk.api.shared.CredentialSharingAppGraph

/**
 * Builds the shared app graph for the harness.
 *
 * Logging goes to Logcat. The [PermissionChecker] reports every permission as granted, because the
 * scripted orchestrator decides which prerequisites are missing, not the device.
 *
 * Metro graph factories need the Metro compiler plugin, so this lives in the app module rather than
 * in test fixtures.
 */
internal fun createHarnessAppGraph(applicationContext: Context): CredentialSharingAppGraph {
    val logger: Logger = MultiLogger(LogcatLogger())
    return createGraphFactory<CredentialSharingAppGraph.Factory>().create(
        applicationContext = applicationContext,
        logger = logger,
        analyticsLogger = SystemAnalyticsLogger(logger),
        permissionChecker = PermissionChecker { emptyList() }
    )
}

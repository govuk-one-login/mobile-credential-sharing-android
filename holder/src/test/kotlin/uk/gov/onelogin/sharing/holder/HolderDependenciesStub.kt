package uk.gov.onelogin.sharing.holder

import io.mockk.mockk
import uk.gov.logging.analytics.FakeAnalyticsLogger
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.Orchestrator

/**
 * Creates [HolderDependencies] for tests, defaulting to fakes and relaxed mocks.
 */
internal fun stubHolderDependencies(
    analyticsLogger: AnalyticsLogger = FakeAnalyticsLogger(),
    orchestrator: Orchestrator.Holder = FakeOrchestrator()
) = HolderDependencies(
    analyticsLogger = analyticsLogger,
    orchestrator = orchestrator,
    resolvePrerequisiteAction = mockk(relaxed = true),
    retryPrerequisitesNavigator = mockk(relaxed = true)
)

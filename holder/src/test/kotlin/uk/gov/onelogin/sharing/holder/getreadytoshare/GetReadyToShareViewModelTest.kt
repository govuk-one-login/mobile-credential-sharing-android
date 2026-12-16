package uk.gov.onelogin.sharing.holder.getreadytoshare

import app.cash.turbine.test
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.test.runTest
import org.hamcrest.CoreMatchers.allOf
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.contains
import org.hamcrest.collection.IsCollectionWithSize.hasSize
import org.junit.Rule
import uk.gov.logging.analytics.FakeAnalyticsLogger
import uk.gov.logging.api.analytics.AnalyticsEvent
import uk.gov.onelogin.sharing.core.MainDispatcherRule
import uk.gov.onelogin.sharing.holder.getreadytoshare.GetReadyToShareTestData.expectedAllowBluetoothButtonEvent
import uk.gov.onelogin.sharing.holder.getreadytoshare.GetReadyToShareTestData.expectedFindOutMoreButtonEvent
import uk.gov.onelogin.sharing.holder.getreadytoshare.GetReadyToShareTestData.expectedScreenEvent
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderCancellation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderPresentation
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.prerequisites.api.Prerequisite
import uk.gov.onelogin.sharing.prerequisites.api.state.BluetoothState
import uk.gov.onelogin.sharing.prerequisites.api.usecases.RetryPrerequisitesNavigator
import uk.gov.onelogin.sharing.prerequisites.api.usecases.RetryPrerequisitesNavigator.NavigationEvent
import uk.gov.onelogin.sharing.prerequisites.impl.MissingPrerequisites
import uk.gov.onelogin.sharing.prerequisites.usecases.RetryPrerequisitesNavigatorExt.from

class GetReadyToShareViewModelTest {

    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    private var navigationEvents = mutableListOf<NavigationEvent>()
    private var hasCalledOnComplete = false
    private var hasCalledResolver = false

    private var initialHolderState: HolderSessionState = HolderSessionState.Preflight(
        listOf(
            MissingPrerequisites.Bluetooth(
                BluetoothState.PermissionNotGranted
            )
        )
    ) { hasCalledOnComplete = true }

    private val orchestrator by lazy {
        FakeOrchestrator(
            initialHolderState = MutableStateFlow(
                initialHolderState
            )
        )
    }

    private val analyticsLogger by lazy {
        FakeAnalyticsLogger()
    }

    private val viewModel by lazy {
        GetReadyToShareViewModel(
            analyticsLogger = analyticsLogger,
            navigator = RetryPrerequisitesNavigator.from(navigationEvents.asFlow()),
            orchestrator = orchestrator,
            resolver = {
                hasCalledResolver = true
            },
            dispatcher = dispatcherRule.testDispatcher,
            mainDispatcher = dispatcherRule.testDispatcher
        )
    }

    @Test
    fun `Resolving prerequisite actions defer to the resolver`() = runTest(
        dispatcherRule.testDispatcher
    ) {
        viewModel.onAllowBluetooth(mockk())

        assertTrue { hasCalledResolver }
    }

    @Test
    fun `Navigation events defer to the provided navigator`() = runTest(
        dispatcherRule.testDispatcher
    ) {
        navigationEvents.add(NavigationEvent.PassedPrerequisites)
        viewModel.recheckPrerequisites()

        viewModel.hasRecheckedPrerequisites.test {
            assertTrue { awaitItem() }
        }

        viewModel.navigationEvent.test {
            assertEquals(
                NavigationEvent.PassedPrerequisites,
                awaitItem()
            )
        }
        viewModel.hasRecheckedPrerequisites.test {
            assertFalse { awaitItem() }
        }
    }

    @Test
    fun `Obtains prerequisites from the holder orchestrator's session state`() = runTest(
        dispatcherRule.testDispatcher
    ) {
        viewModel.prerequisites.test {
            assertThat(
                awaitItem(),
                allOf(
                    hasSize(1),
                    contains(Prerequisite.BLUETOOTH)
                )
            )
        }
    }

    @Test
    fun `Non-preflight states don't provide prerequisites`() = runTest(
        dispatcherRule.testDispatcher
    ) {
        initialHolderState = HolderSessionState.NotStarted

        viewModel.prerequisites.test {
            assertNull(awaitItem())
        }
    }

    @Test
    fun `Rechecking prerequisites defers to the preflight state's lambda`() = runTest(
        dispatcherRule.testDispatcher
    ) {
        viewModel.recheckPrerequisites()

        assertTrue { hasCalledOnComplete }
        viewModel.hasRecheckedPrerequisites.test {
            assertTrue { awaitItem() }
        }
    }

    @Test
    fun `Rechecking non-preflight states performs no action`() = runTest(
        dispatcherRule.testDispatcher
    ) {
        initialHolderState = HolderSessionState.NotStarted

        viewModel.recheckPrerequisites()

        assertFalse { hasCalledOnComplete }
        viewModel.hasRecheckedPrerequisites.test {
            assertTrue { awaitItem() }
        }
    }

    @Test
    fun `Rechecking while terminating does not invoke retained readiness callback`() = runTest(
        dispatcherRule.testDispatcher
    ) {
        var rechecks = 0
        val onComplete: () -> Unit = { rechecks++ }
        val missing = listOf(MissingPrerequisites.Bluetooth(BluetoothState.PermissionNotGranted))
        val sessionState = MutableStateFlow<HolderSessionState>(
            HolderSessionState.Preflight(missing, onComplete = onComplete)
        )
        val displayState = MutableStateFlow(
            HolderDisplayState(
                HolderPresentation.Readiness(missing, onComplete = onComplete),
                HolderCancellation.Cancel
            )
        )
        val viewModel = GetReadyToShareViewModel(
            analyticsLogger = analyticsLogger,
            navigator = RetryPrerequisitesNavigator.from(navigationEvents.asFlow()),
            orchestrator = FakeOrchestrator(
                initialHolderState = sessionState,
                displayState = displayState
            ),
            resolver = {},
            dispatcher = dispatcherRule.testDispatcher,
            mainDispatcher = dispatcherRule.testDispatcher
        )

        viewModel.recheckPrerequisites().join()
        assertEquals(1, rechecks)

        sessionState.value = HolderSessionState.SendingTermination
        displayState.value = displayState.value.copy(cancellation = HolderCancellation.Blocked)

        viewModel.recheckPrerequisites().join()
        assertEquals(1, rechecks)
    }

    @Test
    fun `Sends screen analytics events to the analytics logger`() = verifyAnalyticsEvent(
        viewModel.sendScreenEvent(),
        expectedScreenEvent
    )

    @Test
    fun `Sends a button analytics event when allowing bluetooth`() = verifyAnalyticsEvent(
        viewModel.onAllowBluetooth(mockk(relaxed = true)),
        expectedAllowBluetoothButtonEvent
    )

    @Test
    fun `Sends a button analytics event when finding out more`() = verifyAnalyticsEvent(
        job = viewModel.onFindOutMore(),
        expectedEvent = expectedFindOutMoreButtonEvent
    )

    /**
     * Convenience function for confirming the contents of the analytics logger after performing
     * a [Job] exposed by the [viewModel].
     *
     * Test parameters couldn't be used due to issues with calling view model functions as
     * input parameters.
     */
    private fun verifyAnalyticsEvent(job: Job, expectedEvent: AnalyticsEvent) = runTest {
        job.join()
        assertThat(
            analyticsLogger,
            contains(expectedEvent)
        )
    }
}

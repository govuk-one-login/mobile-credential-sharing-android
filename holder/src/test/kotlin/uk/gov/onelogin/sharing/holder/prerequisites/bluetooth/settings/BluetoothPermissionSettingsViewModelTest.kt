package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.contains
import org.junit.Rule
import org.junit.Test
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.analytics.StoredAnalyticsLogger
import uk.gov.onelogin.sharing.analytics.StoredAnalyticsLoggerMatchers.hasSentEvents
import uk.gov.onelogin.sharing.core.MainDispatcherRule
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsTestData.CANCEL_BUTTON_TEXT
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsTestData.GO_TO_SETTINGS_BUTTON_TEXT
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsTestData.SCREEN_ID
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsTestData.SCREEN_NAME
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.prerequisites.usecases.ResolveHolderPrerequisiteAction
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.prerequisites.api.PrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.contracts.PrerequisiteActionContract
import uk.gov.onelogin.sharing.prerequisites.api.state.BluetoothState
import uk.gov.onelogin.sharing.prerequisites.impl.MissingPrerequisites
import uk.gov.onelogin.sharing.prerequisites.permissions.FakePermissionChecker

class BluetoothPermissionSettingsViewModelTest {

    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    private var recheckCount = 0

    private val holderState = MutableStateFlow<HolderSessionState>(
        HolderSessionState.Preflight(
            missingPrerequisites = listOf(
                MissingPrerequisites.Bluetooth(
                    BluetoothState.PermissionDeniedPermanently
                )
            )
        ) { recheckCount++ }
    )

    private val analyticsLogger = StoredAnalyticsLogger()
    private val orchestrator = FakeOrchestrator(initialHolderState = holderState)
    private val viewModel by lazy {
        BluetoothPermissionSettingsViewModel(
            analyticsLogger = analyticsLogger,
            orchestrator = orchestrator,
            resolver = ResolveHolderPrerequisiteAction(
                orchestrator = orchestrator,
                permissionChecker = FakePermissionChecker(),
                logger = MemorisedLogger()
            ),
            dispatcher = dispatcherRule.testDispatcher
        )
    }

    @Test
    fun `Screen view event sets screen name and id`() = runTest {
        viewModel.sendScreenEvent(SCREEN_NAME).join()

        assertThat(
            analyticsLogger,
            hasSentEvents(contains(BluetoothPermissionSettingsTestData.expectedScreenEvent))
        )

        val event = analyticsLogger.sentAnalyticsEvents.single()
        assertEquals("screen_view", event.eventType)
        assertEquals(SCREEN_NAME.lowercase(), event.parameters["screen_name"])
        assertEquals(SCREEN_ID, event.parameters["screen_id"])
    }

    @Test
    fun `Logs Go to phone settings button event`() = runTest {
        viewModel.sendGoToPhoneSettingsEvent(GO_TO_SETTINGS_BUTTON_TEXT).join()

        assertThat(
            analyticsLogger,
            hasSentEvents(contains(BluetoothPermissionSettingsTestData.expectedGoToSettingsEvent))
        )
    }

    @Test
    fun `Logs Cancel and go back to documents button event`() = runTest {
        viewModel.sendGoToPhoneSettingsEvent(CANCEL_BUTTON_TEXT).join()

        assertThat(
            analyticsLogger,
            hasSentEvents(contains(BluetoothPermissionSettingsTestData.expectedCancelEvent))
        )
    }

    @Test
    fun `Go to settings opens the app permission settings`() = runTest {
        var launchedAction: PrerequisiteAction? = null
        val launcher = object : ActivityResultLauncher<PrerequisiteAction>() {
            override val contract: ActivityResultContract<PrerequisiteAction, *>
                get() = PrerequisiteActionContract

            override fun launch(input: PrerequisiteAction, options: ActivityOptionsCompat?) {
                launchedAction = input
            }

            override fun unregister() = Unit
        }

        viewModel.goToSettings(launcher)
        assertEquals(PrerequisiteAction.OpenAppPermissions, launchedAction)
    }

    @Test
    fun `Resuming without pausing does not recheck prerequisites`() = runTest {
        assertNull(viewModel.onScreenResumed())
        assertEquals(0, recheckCount)
    }

    @Test
    fun `Resuming after pausing rechecks prerequisites`() = runTest {
        viewModel.onScreenPaused()
        viewModel.onScreenResumed()?.join()
        assertNull(viewModel.onScreenResumed())
        assertEquals(1, recheckCount)
    }

    @Test
    fun `Resuming after pausing outside Preflight does not recheck prerequisites`() = runTest {
        holderState.update { HolderSessionState.NotStarted }
        viewModel.onScreenPaused()
        viewModel.onScreenResumed()?.join()
        assertEquals(0, recheckCount)
    }
}

package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings

import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.testing.TestLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.contains
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import uk.gov.logging.analytics.FakeAnalyticsLogger
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.core.MainDispatcherRule
import uk.gov.onelogin.sharing.core.activity.registry.ActivityResultLauncherExt.ProvideActivityResultRegistry
import uk.gov.onelogin.sharing.holder.TestViewModelFactory
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.prerequisites.usecases.ResolveHolderPrerequisiteAction
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.prerequisites.api.PrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.state.BluetoothState
import uk.gov.onelogin.sharing.prerequisites.impl.MissingPrerequisites
import uk.gov.onelogin.sharing.prerequisites.permissions.FakePermissionChecker

@RunWith(AndroidJUnit4::class)
class BluetoothPermissionSettingsScreenTest {

    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule =
        BluetoothPermissionSettingsScreenRule(createComposeRule())

    private var recheckCount = 0

    private val holderState by lazy {
        MutableStateFlow<HolderSessionState>(
            HolderSessionState.Preflight(
                missingPrerequisites = listOf(
                    MissingPrerequisites.Bluetooth(
                        BluetoothState.PermissionDeniedPermanently
                    )
                )
            ) { recheckCount++ }
        )
    }

    private val orchestrator by lazy { FakeOrchestrator(initialHolderState = holderState) }
    private val analyticsLogger by lazy { FakeAnalyticsLogger() }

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

    private val viewModelFactory = TestViewModelFactory(
        viewModelProviders = mapOf(
            BluetoothPermissionSettingsViewModel::class to { viewModel }
        )
    )

    private var launchedAction: Any? = null
    private val testRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?
        ) {
            launchedAction = input
            dispatchResult(requestCode, Unit)
        }
    }

    @Test
    fun `Displays the screen content`() = runTest {
        composeTestRule.run {
            setContent { BluetoothPermissionSettingsContent() }
            assertTitleIsDisplayed()
            assertBodyIsDisplayed()
            assertButtonsAreDisplayed()
        }
    }

    @Test
    fun `Displaying the screen sends a screen view event`() = runTest {
        composeTestRule.run {
            setContent { Render() }
            waitUntil { analyticsLogger.size != 0 }
        }
        assertThat(
            analyticsLogger,
            contains(BluetoothPermissionSettingsTestData.expectedScreenEvent)
        )
    }

    @Test
    fun `Tapping Go to phone settings opens the device permission settings`() = runTest {
        composeTestRule.run {
            setContent { Render() }
            performGoToSettingsClick()
            waitUntil { launchedAction != null }
            assertEquals(PrerequisiteAction.OpenAppPermissions, launchedAction)
            waitUntil { analyticsLogger.size >= 2 }
        }
        assertThat(
            analyticsLogger,
            contains(
                BluetoothPermissionSettingsTestData.expectedScreenEvent,
                BluetoothPermissionSettingsTestData.expectedGoToSettingsEvent
            )
        )
    }

    @Test
    fun `Returning from settings rechecks prerequisites once`() = runTest {
        val lifecycleOwner = TestLifecycleOwner(
            initialState = Lifecycle.State.RESUMED,
            coroutineDispatcher = Dispatchers.Unconfined
        )

        composeTestRule.run {
            setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    Render()
                }
            }
            waitForIdle()

            performGoToSettingsClick()
            waitUntil { launchedAction != null }
            runOnIdle {
                lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            }
            waitUntil("Prerequisites not rechecked on resume") {
                recheckCount == 1
            }
            waitForIdle()
            assertEquals(
                1,
                recheckCount,
                "Prerequisites checked more than once"
            )
        }
    }

    @Test
    fun `Prerequisites are only rechecked on resume after on pause`() = runTest {
        val lifecycleOwner = TestLifecycleOwner(
            initialState = Lifecycle.State.RESUMED,
            coroutineDispatcher = Dispatchers.Unconfined
        )

        composeTestRule.run {
            setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    Render()
                }
            }
            waitForIdle()

            runOnIdle { lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_RESUME) }
            waitForIdle()
            assertEquals(
                0,
                recheckCount,
                "Initial resume should not recheck"
            )

            runOnIdle {
                lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            }
            waitUntil { recheckCount == 1 }
        }
    }

    @Test
    fun `Tapping cancel sends the cancel button event`() = runTest {
        composeTestRule.run {
            setContent { Render() }
            performCancelClick()
            waitUntil("Did not log cancel button event") {
                analyticsLogger.contains(BluetoothPermissionSettingsTestData.expectedCancelEvent)
            }
        }
    }

    @Test
    fun `Displaying the screen in English sends analytics events in English`() = runTest {
        assertAnalyticsEventsAreSentInEnglish()
    }

    @Test
    @Config(qualifiers = "cy")
    fun `Displayed the screen in Welsh sends analytics events in English`() = runTest {
        assertAnalyticsEventsAreSentInEnglish()
    }

    @Test
    fun `Injected viewmodel is used by default`() = runTest {
        composeTestRule.run {
            setContent {
                CompositionLocalProvider(LocalMetroViewModelFactory provides viewModelFactory) {
                    BluetoothPermissionSettingsScreen()
                }
            }
            assertTitleIsDisplayed()
            waitUntil { analyticsLogger.size != 0 }
        }
        assertThat(
            analyticsLogger,
            contains(BluetoothPermissionSettingsTestData.expectedScreenEvent)
        )
    }

    @Test
    fun `Content preview renders the screen content`() = runTest {
        composeTestRule.run {
            setContent { BluetoothPermissionSettingsContentPreview() }
            assertTitleIsDisplayed()
            assertBodyIsDisplayed()
            assertButtonsAreDisplayed()
        }
    }

    private fun assertAnalyticsEventsAreSentInEnglish() {
        composeTestRule.run {
            setContent { Render() }
            performGoToSettingsClick()
            waitUntil { analyticsLogger.size >= 2 }
            performCancelClick()
            waitUntil { analyticsLogger.size >= 3 }
        }
        assertThat(
            analyticsLogger,
            contains(
                BluetoothPermissionSettingsTestData.expectedScreenEvent,
                BluetoothPermissionSettingsTestData.expectedGoToSettingsEvent,
                BluetoothPermissionSettingsTestData.expectedCancelEvent
            )
        )
    }

    @Composable
    fun Render() {
        ProvideActivityResultRegistry(testRegistry) {
            BluetoothPermissionSettingsScreen(viewModel = viewModel)
        }
    }
}

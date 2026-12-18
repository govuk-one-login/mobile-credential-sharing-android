package uk.gov.onelogin.sharing.ui.impl

import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.DialogNavigator
import androidx.navigation.testing.TestNavHostController
import androidx.test.annotation.UiThreadTest
import com.google.testing.junit.testparameterinjector.KotlinTestParameters.namedTestValues
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameters
import dev.zacsweers.metro.createGraphFactory
import io.mockk.mockk
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestParameterInjector
import uk.gov.logging.api.v3.v3dot1.logger.asLegacyEvent
import uk.gov.logging.api.v3dot1.model.TrackEvent.Button
import uk.gov.onelogin.sharing.analytics.RequiredParameterConstants.walletSharingRequiredParameters
import uk.gov.onelogin.sharing.analytics.StoredAnalyticsLogger
import uk.gov.onelogin.sharing.holder.HolderStateToNavigationRoute
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.ConsentPresentation
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs
import uk.gov.onelogin.sharing.orchestration.holder.session.data.NonStartedHolderSessionStates
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.prerequisites.api.state.BluetoothState
import uk.gov.onelogin.sharing.prerequisites.impl.MissingPrerequisites
import uk.gov.onelogin.sharing.sdk.FakeCredentialPresenter
import uk.gov.onelogin.sharing.ui.impl.di.HolderUiGraph

@Suppress("LargeClass")
@RunWith(RobolectricTestParameterInjector::class)
class ShareCredentialTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val analyticsLogger = StoredAnalyticsLogger()

    private val appGraph by lazy {
        createTestAppGraph(analyticsLogger = analyticsLogger)
    }

    private val expectedCloseEvent = Button(
        text = "Close",
        params = walletSharingRequiredParameters
    ).asLegacyEvent()

    private val holderGraph by lazy {
        createTestHolderGraph(appGraph)
    }

    private lateinit var controller: TestNavHostController

    @Test
    @UiThreadTest
    fun `renders holder flow`() = runTest {
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = holderGraph.holderOrchestrator()
        )

        composeTestRule.setContent {
            ShareCredential(component = presenter)
        }

        composeTestRule.waitForIdle()
    }

    @Test
    @UiThreadTest
    fun `Close button exists for incomplete journeys`(
        @TestParameter state: HolderSessionState = namedTestValues(
            "Presenting QR code" to HolderSessionStateStubs.presentingEngagementStub,
            "Preflight (Bluetooth off)" to HolderSessionState.Preflight(emptyList())
        )
    ) = runTest {
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = FakeOrchestrator(
                initialHolderState = MutableStateFlow(state)
            )
        )

        composeTestRule.run {
            setContent { ShareCredential(component = presenter) }
            waitForIdle()
            onNodeWithContentDescription("Close").assertExists()
        }
    }

    @Test
    @UiThreadTest
    fun `Close button is hidden on the device Bluetooth denied screen`() = runTest {
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = FakeOrchestrator(
                initialHolderState = MutableStateFlow(
                    HolderSessionState.Preflight(
                        missingPrerequisites = listOf(
                            MissingPrerequisites.Bluetooth(BluetoothState.PoweredOff)
                        ),
                        enableBluetoothDenied = true
                    )
                )
            )
        )

        composeTestRule.run {
            setContent { ShareCredential(component = presenter) }
            waitForIdle()
            onNodeWithContentDescription("Close").assertDoesNotExist()
        }
    }

    @Test
    @UiThreadTest
    fun `Close button is hidden while awaiting user consent`() = runTest {
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = FakeOrchestrator(
                initialHolderState = MutableStateFlow(
                    HolderSessionState.AwaitingUserConsent(
                        mockk(relaxed = true),
                        mockk(relaxed = true)
                    )
                )
            )
        )

        composeTestRule.run {
            setContent { ShareCredential(component = presenter) }
            waitForIdle()
            onNodeWithContentDescription("Close").assertDoesNotExist()
        }
    }

    @Test
    @UiThreadTest
    fun `Cancel and go back button on the consent screen opens the stop the check dialog`() =
        runTest {
            val presenter = FakeCredentialPresenter(
                appGraph = appGraph,
                orchestrator = FakeOrchestrator(
                    initialHolderState = MutableStateFlow(
                        HolderSessionState.AwaitingUserConsent(
                            request = mockk(relaxed = true),
                            presentation = ConsentPresentation(
                                documents = emptyList(),
                                privacyPolicyUrl = "https://verifier.example/privacy",
                                organizationName = "Organisation Ltd"
                            )
                        )
                    )
                )
            )

            composeTestRule.run {
                setContent { SetupExtendedShareCredential(presenter) }
                waitForIdle()
                onAllNodesWithText("Cancel and go back to documents").onFirst().performClick()
                waitForIdle()
            }

            composeTestRule.waitUntil("Stop the check dialogue wasn't displayed!") {
                composeTestRule.onAllNodesWithText(STOP_CHECK_DIALOG_TITLE)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
        }

    @Test
    @UiThreadTest
    fun `Close button navigates to confirmation dialog for certain states`(
        @TestParameter state: HolderSessionState = namedTestValues(
            "Processing establishment" to HolderSessionState.ProcessingEstablishment()
        )
    ) = runTest {
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = FakeOrchestrator(
                initialHolderState = MutableStateFlow(state)
            )
        )

        performCloseJourneyViaButton(presenter)

        composeTestRule.waitUntil("Stop the check dialogue wasn't displayed!") {
            composeTestRule.onAllNodesWithText(STOP_CHECK_DIALOG_TITLE)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    @Test
    @UiThreadTest
    fun `Stopping the check from the dialog cancels the journey when not awaiting consent`() =
        runTest {
            val orchestrator = FakeOrchestrator(
                initialHolderState = MutableStateFlow(HolderSessionState.ProcessingEstablishment())
            )
            val presenter = FakeCredentialPresenter(
                appGraph = appGraph,
                orchestrator = orchestrator
            )

            performCloseJourneyViaButton(presenter)
            composeTestRule.onNodeWithText(STOP_THE_CHECK_BUTTON).performClick()

            composeTestRule.waitUntil(
                "Stopping the check should have cancelled the journey!"
            ) { orchestrator.cancelCount == 1 }
            assertEquals(0, orchestrator.denyConsentCount)
        }

    @Test
    @UiThreadTest
    fun `Stopping the check from the dialog denies consent when awaiting consent`() = runTest {
        val orchestrator = FakeOrchestrator(
            initialHolderState = MutableStateFlow(
                HolderSessionState.AwaitingUserConsent(
                    request = mockk(relaxed = true),
                    presentation = ConsentPresentation(
                        documents = emptyList(),
                        privacyPolicyUrl = "https://verifier.example/privacy",
                        organizationName = "Organisation Ltd"
                    )
                )
            )
        )
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = orchestrator
        )

        composeTestRule.run {
            setContent { SetupExtendedShareCredential(presenter) }
            waitForIdle()
            onAllNodesWithText("Cancel and go back to documents").onFirst().performClick()
            waitForIdle()
            onNodeWithText(STOP_THE_CHECK_BUTTON).performClick()
        }

        composeTestRule.waitUntil(
            "Stopping the check should have denied consent!"
        ) { orchestrator.denyConsentCount == 1 }
    }

    @Test
    @UiThreadTest
    fun `Continuing with the check closes the dialog without stopping the journey`() = runTest {
        val orchestrator = FakeOrchestrator(
            initialHolderState = MutableStateFlow(HolderSessionState.ProcessingEstablishment())
        )
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = orchestrator
        )

        performCloseJourneyViaButton(presenter)
        composeTestRule.onNodeWithText(STOP_CHECK_DIALOG_TITLE).assertIsDisplayed()
        composeTestRule.onNodeWithText(CONTINUE_WITH_THE_CHECK_BUTTON).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(STOP_CHECK_DIALOG_TITLE).assertDoesNotExist()
        assertEquals(0, orchestrator.cancelCount)
        assertEquals(0, orchestrator.denyConsentCount)
    }

    @Test
    @UiThreadTest
    fun `Stop the check dialog closes when the journey completes`() = runTest {
        val holderState = MutableStateFlow<HolderSessionState>(
            HolderSessionState.ProcessingEstablishment()
        )
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = FakeOrchestrator(initialHolderState = holderState)
        )

        performCloseJourneyViaButton(presenter)
        composeTestRule.onNodeWithText(STOP_CHECK_DIALOG_TITLE).assertIsDisplayed()

        holderState.value = HolderSessionState.Complete.Cancelled

        composeTestRule.waitUntil("Stop the check dialogue wasn't closed!") {
            composeTestRule.onAllNodesWithText(STOP_CHECK_DIALOG_TITLE)
                .fetchSemanticsNodes()
                .isEmpty()
        }
    }

    @Test
    @UiThreadTest
    fun `Stop the check dialog survives state restoration`() = runTest {
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = FakeOrchestrator(
                initialHolderState = MutableStateFlow(HolderSessionState.ProcessingEstablishment())
            )
        )
        val restorationTester = StateRestorationTester(composeTestRule)

        restorationTester.setContent { SetupExtendedShareCredential(presenter) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Close").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(STOP_CHECK_DIALOG_TITLE).assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(STOP_CHECK_DIALOG_TITLE).assertIsDisplayed()
    }

    @Test
    @UiThreadTest
    fun `Close button cancels the journey for certain states`(
        @TestParameter state: HolderSessionState = namedTestValues(
            "Presenting QR code" to HolderSessionStateStubs.presentingEngagementStub,
            "Preflight (Bluetooth off)" to HolderSessionState.Preflight(emptyList())
        )
    ) = runTest {
        val orchestrator = FakeOrchestrator(
            initialHolderState = MutableStateFlow(state)
        )
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = orchestrator
        )

        performCloseJourneyViaButton(presenter)

        composeTestRule.waitUntil(
            "Tapping close should have cancelled the journey!"
        ) { orchestrator.cancelCount == 1 }
    }

    @Test
    @UiThreadTest
    fun `Close button doesn't exist while sharing details`(
        @TestParameter state: HolderSessionState = namedTestValues(
            "Processing response" to HolderSessionState.ProcessingResponse(),
            "Awaiting verifier resolution" to HolderSessionState.AwaitingVerifierResolution()
        )
    ) = runTest {
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = FakeOrchestrator(
                initialHolderState = MutableStateFlow(state)
            )
        )

        composeTestRule.run {
            setContent { ShareCredential(component = presenter) }
            waitForIdle()
            onNodeWithContentDescription("Close").assertDoesNotExist()
        }
    }

    @Test
    @UiThreadTest
    fun `Close button doesn't exist for complete journeys`(
        @TestParameter state: HolderSessionState = namedTestValues(
            "Cancelled" to HolderSessionState.Complete.Cancelled,
            "Failed" to HolderSessionState.Complete.Failed(
                SessionError(
                    "This is a UI test",
                    Exception()
                )
            ),
            "Success" to HolderSessionState.Complete.Success(
                HolderSessionState.Complete.SuccessReason.Approved
            )
        )
    ) = runTest {
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = FakeOrchestrator(
                initialHolderState = MutableStateFlow(state)
            )
        )

        composeTestRule.run {
            setContent { ShareCredential(component = presenter) }
            waitForIdle()
            onNodeWithContentDescription("Close").assertDoesNotExist()
        }
    }

    @Test
    @UiThreadTest
    fun `Close button sends a button analytics event`(
        @TestParameter state: HolderSessionState = namedTestValues(
            "Preflight" to HolderSessionState.Preflight(emptyList()),
            "Presenting QR code" to HolderSessionStateStubs.presentingEngagementStub
        )
    ) = runTest {
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = FakeOrchestrator(
                initialHolderState = MutableStateFlow(state)
            )
        )
        performCloseJourneyViaButton(presenter)
        composeTestRule.waitUntil {
            expectedCloseEvent in analyticsLogger.sentAnalyticsEvents
        }
    }

    @Test
    @UiThreadTest
    fun `System back sends a navigation analytics event`(
        @TestParameter state: HolderSessionState = namedTestValues(
            "Preflight" to HolderSessionState.Preflight(emptyList()),
            "Presenting QR code" to HolderSessionStateStubs.presentingEngagementStub
        )
    ) = runTest {
        val orchestrator = FakeOrchestrator(initialHolderState = MutableStateFlow(state))
        val presenter = FakeCredentialPresenter(appGraph = appGraph, orchestrator = orchestrator)
        var backPressDispatcher: OnBackPressedDispatcherOwner? = null

        composeTestRule.setContent {
            backPressDispatcher = LocalOnBackPressedDispatcherOwner.current
            val uiGraph = remember(presenter.appGraph, presenter.orchestrator) {
                createGraphFactory<HolderUiGraph.Factory>()
                    .create(presenter.appGraph, presenter.orchestrator)
            }
            controller = TestNavHostController(LocalContext.current).apply {
                navigatorProvider.addNavigator(ComposeNavigator())
                navigatorProvider.addNavigator(DialogNavigator())
            }

            ShareCredential(
                analyticsLogger = analyticsLogger,
                orchestrator = orchestrator,
                holderSessionState = orchestrator.holderSessionState,
                viewModelFactory = uiGraph.metroViewModelFactory,
                navController = controller
            )
        }
        composeTestRule.waitForIdle()
        backPressDispatcher!!.onBackPressedDispatcher.onBackPressed()
        composeTestRule.waitUntil {
            expectedCloseEvent in analyticsLogger.sentAnalyticsEvents
        }
        assertEquals(
            1,
            analyticsLogger.sentAnalyticsEvents.count { it == expectedCloseEvent }
        )
    }

    @Test
    @UiThreadTest
    fun `start is called when state is NotStarted`() = runTest {
        val orchestrator = FakeOrchestrator(
            initialHolderState = MutableStateFlow(HolderSessionState.NotStarted)
        )
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = orchestrator
        )

        composeTestRule.setContent { ShareCredential(component = presenter) }
        composeTestRule.waitForIdle()

        composeTestRule.waitUntil { orchestrator.startCount == 1 }
    }

    @Test
    @UiThreadTest
    fun `start is called when there is no session`() = runTest {
        val orchestrator = FakeOrchestrator()
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = orchestrator
        )

        composeTestRule.setContent {
            val uiGraph = remember(presenter.appGraph, presenter.orchestrator) {
                createGraphFactory<HolderUiGraph.Factory>()
                    .create(presenter.appGraph, presenter.orchestrator)
            }

            ShareCredential(
                analyticsLogger = analyticsLogger,
                orchestrator = orchestrator,
                holderSessionState = MutableStateFlow(null),
                viewModelFactory = uiGraph.metroViewModelFactory
            )
        }

        composeTestRule.waitUntil { orchestrator.startCount == 1 }
    }

    @Test
    @UiThreadTest
    fun `start is not called when state is not NotStarted`(
        @TestParameter(valuesProvider = NonStartedHolderSessionStates::class)
        state: HolderSessionState
    ) = runTest {
        val orchestrator = FakeOrchestrator(
            initialHolderState = MutableStateFlow(state)
        )
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = orchestrator
        )

        composeTestRule.setContent { ShareCredential(component = presenter) }
        composeTestRule.waitForIdle()

        assertEquals(0, orchestrator.startCount)
    }

    @TestParameters(valuesProvider = HolderStateToNavigationRoute::class)
    @Test
    @UiThreadTest
    fun `Session state maps to navigation routes`(
        state: HolderSessionState,
        assertion: TestNavHostController.() -> Boolean
    ) = runTest {
        val orchestrator = FakeOrchestrator(
            initialHolderState = MutableStateFlow(state)
        )
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = orchestrator
        )

        composeTestRule.setContent {
            val uiGraph = remember(presenter.appGraph, presenter.orchestrator) {
                createGraphFactory<HolderUiGraph.Factory>()
                    .create(presenter.appGraph, presenter.orchestrator)
            }
            controller = TestNavHostController(LocalContext.current).apply {
                navigatorProvider.addNavigator(ComposeNavigator())
                navigatorProvider.addNavigator(DialogNavigator())
            }

            ShareCredential(
                analyticsLogger = analyticsLogger,
                orchestrator = orchestrator,
                holderSessionState = orchestrator.holderSessionState,
                viewModelFactory = uiGraph.metroViewModelFactory,
                navController = controller
            )
        }

        composeTestRule.waitForIdle()

        composeTestRule.waitUntil {
            assertion(controller)
        }
    }

    @Test
    @UiThreadTest
    fun `Approved session restores Details shared on a fresh nav graph`() = runTest {
        val orchestrator = FakeOrchestrator(
            initialHolderState = MutableStateFlow(HolderSessionState.Complete.Success())
        )
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = orchestrator
        )

        composeTestRule.setContent {
            val uiGraph = remember(presenter.appGraph, presenter.orchestrator) {
                createGraphFactory<HolderUiGraph.Factory>()
                    .create(presenter.appGraph, presenter.orchestrator)
            }
            controller = TestNavHostController(LocalContext.current).apply {
                navigatorProvider.addNavigator(ComposeNavigator())
                navigatorProvider.addNavigator(DialogNavigator())
            }

            ShareCredential(
                analyticsLogger = analyticsLogger,
                orchestrator = orchestrator,
                holderSessionState = orchestrator.holderSessionState,
                viewModelFactory = uiGraph.metroViewModelFactory,
                navController = controller
            )
        }

        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(
            "Current route: ${controller.currentDestination?.route}"
        ) {
            controller.currentDestination?.route
                ?.contains("AwaitingVerifierResolution") == true
        }

        composeTestRule.onNodeWithText("Details shared").assertIsDisplayed()
        composeTestRule.onNodeWithTag("progressIndicator").assertDoesNotExist()
        assertEquals(0, orchestrator.startCount)
    }

    @Test
    @UiThreadTest
    fun `System back is swallowed while sharing details`(
        @TestParameter state: HolderSessionState = namedTestValues(
            "Processing response" to HolderSessionState.ProcessingResponse(),
            "Awaiting verifier resolution" to HolderSessionState.AwaitingVerifierResolution()
        )
    ) = runTest {
        val orchestrator = FakeOrchestrator(
            initialHolderState = MutableStateFlow(state)
        )
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = orchestrator
        )
        var backDispatcher: OnBackPressedDispatcherOwner? = null

        composeTestRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current
            val uiGraph = remember(presenter.appGraph, presenter.orchestrator) {
                createGraphFactory<HolderUiGraph.Factory>()
                    .create(presenter.appGraph, presenter.orchestrator)
            }
            controller = TestNavHostController(LocalContext.current).apply {
                navigatorProvider.addNavigator(ComposeNavigator())
                navigatorProvider.addNavigator(DialogNavigator())
            }

            ShareCredential(
                analyticsLogger = analyticsLogger,
                orchestrator = orchestrator,
                holderSessionState = orchestrator.holderSessionState,
                viewModelFactory = uiGraph.metroViewModelFactory,
                navController = controller
            )
        }
        composeTestRule.waitForIdle()

        val routeBeforeBack = controller.currentDestination?.route
        backDispatcher!!.onBackPressedDispatcher.onBackPressed()
        composeTestRule.waitForIdle()

        assertEquals(routeBeforeBack, controller.currentDestination?.route)
        assertEquals(0, orchestrator.cancelCount)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    @UiThreadTest
    fun `CloseButtonAppBar shows the close icon when showClose is true`() = runTest {
        composeTestRule.run {
            setContent { CloseButtonAppBar(showClose = true) }
            waitForIdle()
            onNodeWithContentDescription("Close").assertExists()
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    @UiThreadTest
    fun `CloseButtonAppBar hides the close icon when showClose is false`() = runTest {
        composeTestRule.run {
            setContent { CloseButtonAppBar(showClose = false) }
            waitForIdle()
            onNodeWithContentDescription("Close").assertDoesNotExist()
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    @UiThreadTest
    fun `CloseButtonAppBar invokes onCancel when the close icon is tapped`() = runTest {
        var cancelled = false
        composeTestRule.run {
            setContent { CloseButtonAppBar(showClose = true, onCancel = { cancelled = true }) }
            waitForIdle()
            onNodeWithContentDescription("Close").performClick()
            waitForIdle()
        }
        assertEquals(true, cancelled)
    }

    private fun performCloseJourneyViaButton(presenter: FakeCredentialPresenter) {
        composeTestRule.run {
            setContent { SetupExtendedShareCredential(presenter) }
            waitForIdle()
            onNodeWithContentDescription("Close").performClick()
            waitForIdle()
        }
    }

    @Composable
    private fun SetupExtendedShareCredential(presenter: FakeCredentialPresenter) {
        val uiGraph = remember(presenter.appGraph, presenter.orchestrator) {
            createGraphFactory<HolderUiGraph.Factory>()
                .create(presenter.appGraph, presenter.orchestrator)
        }
        val context = LocalContext.current
        controller = TestNavHostController(context).apply {
            navigatorProvider.addNavigator(ComposeNavigator())
            navigatorProvider.addNavigator(DialogNavigator())
        }
        val orchestrator = uiGraph.holderOrchestrator()

        ShareCredential(
            analyticsLogger = presenter.appGraph.analyticsLogger(),
            orchestrator = orchestrator,
            holderSessionState = presenter.orchestrator.holderSessionState,
            navController = controller,
            viewModelFactory = uiGraph.metroViewModelFactory
        )
    }

    private companion object {
        const val STOP_CHECK_DIALOG_TITLE = "Are you sure you want to stop the check?"
        const val STOP_THE_CHECK_BUTTON = "Stop the check"
        const val CONTINUE_WITH_THE_CHECK_BUTTON = "Continue with the check"
    }
}

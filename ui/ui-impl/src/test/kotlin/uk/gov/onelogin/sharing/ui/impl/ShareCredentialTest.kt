package uk.gov.onelogin.sharing.ui.impl

import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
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
import uk.gov.onelogin.sharing.holder.R as holderR
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderCancellation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderPresentation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderResolution
import uk.gov.onelogin.sharing.orchestration.holder.session.ConsentPresentation
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs
import uk.gov.onelogin.sharing.orchestration.holder.session.data.NonStartedHolderSessionStates
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.prerequisites.api.state.BluetoothState
import uk.gov.onelogin.sharing.prerequisites.impl.MissingPrerequisites
import uk.gov.onelogin.sharing.sdk.FakeCredentialPresenter
import uk.gov.onelogin.sharing.ui.impl.di.HolderUiGraph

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

            composeTestRule.waitUntil(
                "Unexpected route found!: ${controller.currentDestination?.route}"
            ) {
                controller.currentDestination?.route
                    ?.contains("HolderCancellationDialogRoute")
                    ?: false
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

        composeTestRule.waitUntil(
            "Unexpected route found!: ${controller.currentDestination?.route}"
        ) {
            controller.currentDestination?.route
                ?.contains("HolderCancellationDialogRoute")
                ?: false
        }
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
    fun `Denied success dismisses the Holder result without resetting`() = runTest {
        val orchestrator = FakeOrchestrator(
            initialHolderState = MutableStateFlow(
                HolderSessionState.Complete.Success(
                    HolderSessionState.Complete.SuccessReason.Denied
                )
            )
        )
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = orchestrator
        )

        composeTestRule.setContent { ShareCredential(component = presenter) }

        composeTestRule.waitUntil(
            "Denied success should dismiss the Holder result"
        ) { orchestrator.holderStopCount == 1 }
        assertEquals(0, orchestrator.resetCount)
    }

    @Test
    @UiThreadTest
    fun `Idle display starts sharing`() = runTest {
        val orchestrator = FakeOrchestrator(
            displayState = MutableStateFlow(HolderDisplayState()),
            initialHolderState = MutableStateFlow(HolderSessionState.Complete.Success())
        )
        val presenter = FakeCredentialPresenter(
            appGraph = appGraph,
            orchestrator = orchestrator
        )

        composeTestRule.setContent { SetupExtendedShareCredential(presenter) }
        composeTestRule.waitForIdle()

        composeTestRule.waitUntil { orchestrator.startCount == 1 }
        assertEquals(
            "HolderPrerequisitesRoute",
            controller.currentDestination?.route?.substringAfterLast('.')
        )
        composeTestRule.onNodeWithTag("progressIndicator").assertIsDisplayed()
    }

    @Test
    @UiThreadTest
    fun `A display already in progress or resolved does not start another journey`(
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
    fun `Holder display maps to navigation routes`(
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
                holderDisplayState = orchestrator.holderDisplayState,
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
                holderDisplayState = orchestrator.holderDisplayState,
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
        composeTestRule.onNodeWithText("Go back to documents").assertIsDisplayed()
        composeTestRule.onNodeWithTag("progressIndicator").assertDoesNotExist()
        assertEquals(0, orchestrator.startCount)
    }

    @Test
    @UiThreadTest
    fun `Display drives Holder UI independently of protocol state`() = runTest {
        val engagement = HolderSessionStateStubs.engagementPresentationStub.copy(qrPayload = "qr")
        val displayState = MutableStateFlow(
            HolderDisplayState(
                presentation = HolderPresentation.Engagement(engagement),
                cancellation = HolderCancellation.Cancel
            )
        )
        val orchestrator = FakeOrchestrator(displayState = displayState)
        val presenter = FakeCredentialPresenter(appGraph = appGraph, orchestrator = orchestrator)
        lateinit var backDispatcher: OnBackPressedDispatcherOwner
        lateinit var qrDescription: String

        composeTestRule.run {
            setContent {
                backDispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current)
                qrDescription =
                    LocalContext.current.getString(holderR.string.holder_qr_code_alt_text)
                SetupExtendedShareCredential(presenter)
            }
            waitForIdle()
            waitUntil(5_000) {
                onAllNodes(hasContentDescription(qrDescription)).fetchSemanticsNodes().isNotEmpty()
            }
            val qrEntry = controller.currentBackStackEntry
            onNodeWithContentDescription(qrDescription).assertExists()
            onNodeWithContentDescription("Close").assertExists()
            assertEquals(0, orchestrator.startCount)

            displayState.value = displayState.value.copy(
                presentation = HolderPresentation.Engagement(engagement.copy(qrPayload = null)),
                cancellation = HolderCancellation.Blocked
            )
            waitUntil(5_000) {
                onAllNodes(hasContentDescription(qrDescription)).fetchSemanticsNodes().isEmpty()
            }
            onNodeWithContentDescription(qrDescription).assertDoesNotExist()
            onNodeWithContentDescription("Close").assertDoesNotExist()
            backDispatcher.onBackPressedDispatcher.onBackPressed()
            waitForIdle()
            assertEquals(qrEntry, controller.currentBackStackEntry)
            assertEquals(0, orchestrator.cancelCount)

            displayState.value = HolderDisplayState(
                presentation = HolderPresentation.Resolution(HolderResolution.Approved)
            )
            waitUntil {
                controller.currentDestination?.route?.contains("AwaitingVerifierResolution") == true
            }
            onNodeWithText("Details shared").assertIsDisplayed()
        }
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
                holderDisplayState = orchestrator.holderDisplayState,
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
        controller = remember(context) {
            TestNavHostController(context).apply {
                navigatorProvider.addNavigator(ComposeNavigator())
                navigatorProvider.addNavigator(DialogNavigator())
            }
        }
        val orchestrator = uiGraph.holderOrchestrator()

        ShareCredential(
            analyticsLogger = presenter.appGraph.analyticsLogger(),
            orchestrator = orchestrator,
            holderDisplayState = presenter.orchestrator.holderDisplayState,
            navController = controller,
            viewModelFactory = uiGraph.metroViewModelFactory
        )
    }
}

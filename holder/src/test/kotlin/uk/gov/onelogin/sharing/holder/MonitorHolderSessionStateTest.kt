package uk.gov.onelogin.sharing.holder

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.DialogNavigator
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import androidx.navigation.testing.TestNavHostController
import androidx.test.annotation.UiThreadTest
import com.google.testing.junit.testparameterinjector.TestParameters
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.MetroViewModelFactory
import io.mockk.mockk
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestParameterInjector
import uk.gov.onelogin.sharing.holder.HolderRoutes.configureHolderRoutes
import uk.gov.onelogin.sharing.holder.cancellation.HolderCancellationScreenRoute
import uk.gov.onelogin.sharing.holder.consent.HolderConsentRoute
import uk.gov.onelogin.sharing.holder.prerequisites.HolderPrerequisitesRoute
import uk.gov.onelogin.sharing.holder.qrcode.QrCodeRoute
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.awaitingUserConsentStub
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.engagementPresentationStub

@RunWith(RobolectricTestParameterInjector::class)
class MonitorHolderSessionStateTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val viewModelFactory: MetroViewModelFactory = mockk(relaxed = true)

    private lateinit var controller: TestNavHostController
    private lateinit var context: Context

    @Test
    @UiThreadTest
    @TestParameters(valuesProvider = HolderStateToNavigationRoute::class)
    fun `Session state converts to navigation route`(
        state: HolderSessionState,
        assertion: TestNavHostController.() -> Boolean
    ) = runTest {
        composeTestRule.run {
            setContent {
                context = LocalContext.current
                controller = TestNavHostController(context).apply {
                    navigatorProvider.addNavigator(ComposeNavigator())
                    navigatorProvider.addNavigator(DialogNavigator())
                }

                Render(viewModelFactory)
            }

            convertSessionStateToNavigation(
                context = context,
                navController = controller,
                state = state
            ).invoke()

            waitUntil {
                assertion(controller)
            }
        }
    }

    @Test
    @UiThreadTest
    fun `Complete Expired performs no navigation`() = runTest {
        composeTestRule.run {
            setContent {
                context = LocalContext.current
                controller = TestNavHostController(context).apply {
                    navigatorProvider.addNavigator(ComposeNavigator())
                    navigatorProvider.addNavigator(DialogNavigator())
                }

                Render(viewModelFactory)
            }

            val startRoute = controller.currentBackStackEntry?.destination?.route

            convertSessionStateToNavigation(
                context = context,
                navController = controller,
                state = HolderSessionState.Complete.Expired
            ).invoke()

            assert(controller.currentBackStackEntry?.destination?.route == startRoute)
        }
    }

    @Test
    @UiThreadTest
    fun `NotStarted during refresh stays on the QR screen`() = runTest {
        composeTestRule.run {
            setContent {
                context = LocalContext.current
                controller = TestNavHostController(context).apply {
                    navigatorProvider.addNavigator(ComposeNavigator())
                    navigatorProvider.addNavigator(DialogNavigator())
                }

                Render(viewModelFactory)
            }

            // Arrive on the QR screen (as during an active presentation / grace window).
            convertSessionStateToNavigation(
                context = context,
                navController = controller,
                state = HolderSessionState.PresentingEngagement(
                    engagementPresentationStub.copy(qrPayload = "qr")
                )
            ).invoke()
            waitUntil {
                controller.currentBackStackEntry?.destination
                    ?.route == QrCodeRoute::class.qualifiedName
            }

            // Refresh emits a transient NotStarted for the new session. While already presenting,
            // this must NOT navigate away (e.g. to the Prerequisites screen).
            convertSessionStateToNavigation(
                context = context,
                navController = controller,
                state = HolderSessionState.NotStarted
            ).invoke()

            assert(
                controller.currentBackStackEntry?.destination
                    ?.route == QrCodeRoute::class.qualifiedName
            )
        }
    }

    @Test
    @UiThreadTest
    fun `NotStarted when not presenting navigates to the Prerequisites screen`() = runTest {
        composeTestRule.run {
            setContent {
                context = LocalContext.current
                controller = TestNavHostController(context).apply {
                    navigatorProvider.addNavigator(ComposeNavigator())
                    navigatorProvider.addNavigator(DialogNavigator())
                }

                Render(viewModelFactory)
            }

            // From the journey start (not on the QR screen), NotStarted still routes to
            // Prerequisites as normal.
            convertSessionStateToNavigation(
                context = context,
                navController = controller,
                state = HolderSessionState.NotStarted
            ).invoke()

            waitUntil {
                controller.currentBackStackEntry?.destination
                    ?.route == HolderPrerequisitesRoute::class.qualifiedName
            }
        }
    }

    @Test
    @UiThreadTest
    fun `PresentingEngagement while already on the QR screen does not re-navigate`() = runTest {
        composeTestRule.run {
            setContent {
                context = LocalContext.current
                controller = TestNavHostController(context).apply {
                    navigatorProvider.addNavigator(ComposeNavigator())
                    navigatorProvider.addNavigator(DialogNavigator())
                }

                Render(viewModelFactory)
            }

            // First arrival at the QR screen.
            convertSessionStateToNavigation(
                context = context,
                navController = controller,
                state = HolderSessionState.PresentingEngagement(
                    engagementPresentationStub.copy(qrPayload = "qr_a")
                )
            ).invoke()
            waitUntil {
                controller.currentBackStackEntry?.destination
                    ?.route == QrCodeRoute::class.qualifiedName
            }
            val backStackSize = controller.currentBackStack.value.size

            // A refreshed PresentingEngagement must not push another navigation; the QR content is
            // updated in place by the ViewModel.
            convertSessionStateToNavigation(
                context = context,
                navController = controller,
                state = HolderSessionState.PresentingEngagement(
                    engagementPresentationStub.copy(qrPayload = "qr_b")
                )
            ).invoke()

            assert(
                controller.currentBackStackEntry?.destination
                    ?.route == QrCodeRoute::class.qualifiedName
            )
            assert(controller.currentBackStack.value.size == backStackSize)
        }
    }

    @Test
    fun `Consent updates do not trigger repeat navigation`() = runTest {
        val consent = awaitingUserConsentStub as HolderSessionState.AwaitingUserConsent
        val busyConsent = consent.copy(
            presentation = consent.presentation.copy(isBusy = true)
        )

        val states = flowOf(
            HolderSessionState.ProcessingEstablishment(),
            consent,
            busyConsent,
            consent,
            HolderSessionState.ProcessingResponse()
        ).ignoreConsentUpdates().toList()

        assertEquals(
            listOf(
                HolderSessionState.ProcessingEstablishment(),
                consent,
                HolderSessionState.ProcessingResponse()
            ),
            states
        )
    }

    @Test
    @UiThreadTest
    fun `Monitoring the session navigates as the state changes`() = runTest {
        val sessionState = MutableStateFlow(awaitingUserConsentStub)

        composeTestRule.run {
            setContent {
                val localContext = LocalContext.current
                controller = remember {
                    TestNavHostController(localContext).apply {
                        navigatorProvider.addNavigator(ComposeNavigator())
                        navigatorProvider.addNavigator(DialogNavigator())
                    }
                }

                NavHost(navController = controller, startDestination = HolderRoutes) {
                    navigation<HolderRoutes>(startDestination = HolderPrerequisitesRoute) {
                        composable<HolderPrerequisitesRoute> { }
                        composable<HolderConsentRoute> { }
                        composable<HolderCancellationScreenRoute> { }
                    }
                }

                MonitorHolderSessionState(
                    holderSessionState = sessionState,
                    navController = controller
                )
            }

            waitUntil(timeoutMillis = 5_000) {
                controller.currentDestination?.route == HolderConsentRoute::class.qualifiedName
            }

            sessionState.value = HolderSessionState.Complete.Cancelled

            waitUntil(timeoutMillis = 5_000) {
                controller.currentDestination?.route ==
                    HolderCancellationScreenRoute::class.qualifiedName
            }
        }
    }

    @Test
    @UiThreadTest
    fun `No session navigates the same way as NotStarted`() = runTest {
        val sessionState = MutableStateFlow<HolderSessionState?>(awaitingUserConsentStub)

        composeTestRule.run {
            setContent {
                val localContext = LocalContext.current
                controller = remember {
                    TestNavHostController(localContext).apply {
                        navigatorProvider.addNavigator(ComposeNavigator())
                        navigatorProvider.addNavigator(DialogNavigator())
                    }
                }

                NavHost(navController = controller, startDestination = HolderRoutes) {
                    navigation<HolderRoutes>(startDestination = HolderPrerequisitesRoute) {
                        composable<HolderPrerequisitesRoute> {}
                        composable<HolderConsentRoute> {}
                    }
                }

                MonitorHolderSessionState(
                    holderSessionState = sessionState,
                    navController = controller
                )
            }

            waitUntil(5_000) {
                controller.currentDestination?.route == HolderConsentRoute::class.qualifiedName
            }

            sessionState.value = null

            waitUntil(5_000) {
                controller.currentDestination?.route ==
                    HolderPrerequisitesRoute::class.qualifiedName
            }
        }
    }

    @Composable
    private fun Render(viewModelFactory: MetroViewModelFactory) {
        CompositionLocalProvider(
            LocalMetroViewModelFactory provides viewModelFactory
        ) {
            NavHost(
                navController = controller,
                startDestination = HolderRoutes
            ) {
                configureHolderRoutes()
            }
        }
    }
}

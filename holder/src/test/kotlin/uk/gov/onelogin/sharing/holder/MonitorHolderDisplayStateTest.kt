package uk.gov.onelogin.sharing.holder

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestParameterInjector
import uk.gov.onelogin.sharing.holder.HolderRoutes.configureHolderRoutes
import uk.gov.onelogin.sharing.holder.prerequisites.HolderPrerequisitesRoute
import uk.gov.onelogin.sharing.holder.qrcode.QrCodeRoute
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderCancellation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderPresentation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.toHolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.engagementPresentationStub

@RunWith(RobolectricTestParameterInjector::class)
class MonitorHolderDisplayStateTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val viewModelFactory: MetroViewModelFactory = mockk(relaxed = true)

    private lateinit var controller: TestNavHostController
    private lateinit var context: Context

    @Test
    @UiThreadTest
    @TestParameters(valuesProvider = HolderStateToNavigationRoute::class)
    fun `Display presentation selects its destination`(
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

            state.toHolderDisplayState().presentation.destination().navigate(context, controller)

            waitUntil {
                assertion(controller)
            }
        }
    }

    @Test
    @UiThreadTest
    fun `Idle leaves the current destination in place`() = runTest {
        composeTestRule.run {
            setContent {
                context = LocalContext.current
                controller = TestNavHostController(context).apply {
                    navigatorProvider.addNavigator(ComposeNavigator())
                    navigatorProvider.addNavigator(DialogNavigator())
                }

                Render(viewModelFactory)
            }

            controller.navigate("result")
            HolderPresentation.Idle.destination().navigate(context, controller)

            assertEquals("result", controller.currentDestination?.route)
        }
    }

    @Test
    @UiThreadTest
    fun `QR stays on the same back stack entry while hidden for refresh`() = runTest {
        val engagement = engagementPresentationStub.copy(qrPayload = "qr")
        val displayState = MutableStateFlow(
            HolderDisplayState(HolderPresentation.Engagement(engagement), HolderCancellation.Cancel)
        )
        composeTestRule.run {
            setContent {
                context = LocalContext.current
                controller = TestNavHostController(context).apply {
                    navigatorProvider.addNavigator(ComposeNavigator())
                    navigatorProvider.addNavigator(DialogNavigator())
                }

                NavHost(navController = controller, startDestination = HolderRoutes) {
                    navigation<HolderRoutes>(startDestination = HolderPrerequisitesRoute) {
                        composable<HolderPrerequisitesRoute> { }
                        composable<QrCodeRoute> { }
                    }
                }
                MonitorHolderDisplayState(displayState, controller)
            }
            waitUntil {
                controller.currentDestination?.route == QrCodeRoute::class.qualifiedName
            }
            val qrEntry = controller.currentBackStackEntry

            displayState.value = displayState.value.copy(
                presentation = HolderPresentation.Engagement(engagement.copy(qrPayload = null))
            )
            waitForIdle()
            assertEquals(qrEntry, controller.currentBackStackEntry)

            displayState.value = displayState.value.copy(
                presentation = HolderPresentation.Engagement(engagement.copy(qrPayload = "new-qr"))
            )
            waitForIdle()
            assertEquals(qrEntry, controller.currentBackStackEntry)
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
                composable("result") { }
            }
        }
    }
}

package uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection

import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.testing.TestNavHostController
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterValuesProvider
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestParameterInjector
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.logging.analytics.FakeAnalyticsLogger
import uk.gov.onelogin.sharing.core.MainDispatcherRule
import uk.gov.onelogin.sharing.holder.TestViewModelFactory
import uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection.BleConnectionErrorNavigationExt.configureBleConnectionError
import uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection.BleConnectionErrorNavigationExt.navigateToBleConnectionError
import uk.gov.onelogin.sharing.holder.navigation.TestNavHostControllerHelper.prepareController
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason

private const val START_DESTINATION = "Unit test"

@RunWith(RobolectricTestParameterInjector::class)
class BleConnectionErrorNavigationExtTest {

    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = BleConnectionErrorScreenRule()

    private lateinit var controller: TestNavHostController
    private var backPressOwner: OnBackPressedDispatcherOwner? = null

    private val orchestrator = FakeOrchestrator(
        initialHolderState = MutableStateFlow(
            HolderSessionState.Complete.Failed(
                SessionError("Connection lost", SessionErrorReason.CannotSendMessage)
            )
        )
    )

    private val viewModel by lazy {
        BleConnectionErrorViewModel(
            analyticsLogger = FakeAnalyticsLogger(),
            orchestrator = orchestrator,
            dispatcher = dispatcherRule.testDispatcher
        )
    }

    private val factory = TestViewModelFactory(
        viewModelProviders = mapOf(BleConnectionErrorViewModel::class to { viewModel })
    )

    @Test
    fun `Ble connection error screen exists in navigation graph`() = runTest {
        composeTestRule.run {
            render()
            navigateToScreen()
            assertValidUi()
        }
    }

    @Test
    fun `Leaving the screen resets the session and pops it off the back stack`(
        @TestParameter(valuesProvider = LeaveActionProvider::class) action: LeaveAction
    ) = runTest {
        composeTestRule.run {
            render()
            navigateToScreen()

            action.perform(this) { backPressOwner }
            waitForIdle()

            waitUntil("Did not leave via action $action") {
                controller.currentBackStackEntry?.destination?.route == START_DESTINATION
            }
        }
        assertEquals(1, orchestrator.resetCount)
        assertEquals(0, orchestrator.cancelCount)
    }

    data class LeaveAction(
        val description: String,
        val perform: BleConnectionErrorScreenRule.(
            backPressedDispatcherOwner: () -> OnBackPressedDispatcherOwner?
        ) -> Unit
    ) {
        override fun toString(): String = description
    }

    class LeaveActionProvider : TestParameterValuesProvider() {
        override fun provideValues(context: Context?): List<LeaveAction> = listOf(
            LeaveAction(description = "Cancel button") { performCancelClick() },
            LeaveAction(description = "Back pressed dispatcher") { owner ->
                runOnUiThread { owner()?.onBackPressedDispatcher?.onBackPressed() }
            }
        )
    }

    private fun BleConnectionErrorScreenRule.render() {
        setContent {
            backPressOwner = LocalOnBackPressedDispatcherOwner.current
            controller = prepareController(LocalContext.current)

            CompositionLocalProvider(LocalMetroViewModelFactory provides factory) {
                GdsTheme {
                    NavHost(navController = controller, startDestination = START_DESTINATION) {
                        composable(START_DESTINATION) {
                            Button(onClick = { controller.navigateToBleConnectionError() }) {
                                Text("Navigate")
                            }
                        }
                        configureBleConnectionError()
                    }
                }
            }
        }
    }

    private fun BleConnectionErrorScreenRule.navigateToScreen() {
        onNodeWithText("Navigate").onParent().performClick()
        waitUntil {
            controller.currentDestination?.hasRoute<BleConnectionErrorRoute>() == true
        }
        waitForIdle()
    }
}

package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings

import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.DialogNavigator
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.testing.TestNavHostController
import androidx.navigation.toRoute
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterValuesProvider
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.MetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import kotlin.getValue
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestParameterInjector
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.logging.analytics.FakeAnalyticsLogger
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.core.MainDispatcherRule
import uk.gov.onelogin.sharing.holder.HolderRoutes
import uk.gov.onelogin.sharing.holder.StubMetroViewModelFactory
import uk.gov.onelogin.sharing.holder.navigation.TestNavHostControllerHelper.prepareController
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsNavigationExt.configureBluetoothPermissionSettings
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsNavigationExt.navigateToBluetoothPermissionSettings
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.prerequisites.usecases.ResolveHolderPrerequisiteAction
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs
import uk.gov.onelogin.sharing.prerequisites.permissions.FakePermissionChecker

@RunWith(RobolectricTestParameterInjector::class)
class BluetoothPermissionSettingsNavigationExtTest {

    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = BluetoothPermissionSettingsScreenRule()

    private lateinit var controller: TestNavHostController
    private var onBackPressedDispatcherOwner: OnBackPressedDispatcherOwner? = null

    private val orchestrator by lazy {
        FakeOrchestrator(
            initialHolderState = MutableStateFlow(
                HolderSessionStateStubs.preflightBluetoothPermissionPermanentlyDenied
            )
        )
    }

    private val viewModel by lazy {
        BluetoothPermissionSettingsViewModel(
            analyticsLogger = FakeAnalyticsLogger(),
            orchestrator = orchestrator,
            resolver = ResolveHolderPrerequisiteAction(
                logger = MemorisedLogger(),
                orchestrator = orchestrator,
                permissionChecker = FakePermissionChecker()
            ),
            dispatcher = dispatcherRule.testDispatcher
        )
    }

    private val viewModelFactory: MetroViewModelFactory by lazy {
        StubMetroViewModelFactory(
            viewModelProviders = mapOf(
                BluetoothPermissionSettingsViewModel::class to { viewModel }
            )
        )
    }

    @Test
    fun `Bluetooth permission settings screen exists in the navigation graph`() = runTest {
        composeTestRule.run {
            setNavContent()
            enterPermissionSettings()
            assertTitleIsDisplayed()
            assertBodyIsDisplayed()
            assertButtonsAreDisplayed()
        }
    }

    @Test
    fun `Every way of leaving the screen pops it off the back stack`(
        @TestParameter(valuesProvider = LeaveActionProvider::class) action: LeaveAction
    ) = runTest {
        composeTestRule.run {
            setNavContent()
            enterPermissionSettings()

            action.perform(
                this,
                controller,
                onBackPressedDispatcherOwner
            )

            waitUntil {
                controller.currentDestination?.route == START_DESTINATION
            }
            assertTitleDoesNotExist()
        }
    }

    data class LeaveAction(
        val description: String,
        val perform: BluetoothPermissionSettingsScreenRule.(
            controller: TestNavHostController,
            backPressedDispatcherOwner: OnBackPressedDispatcherOwner?
        ) -> Unit
    ) {
        override fun toString(): String = description
    }

    class LeaveActionProvider : TestParameterValuesProvider() {
        override fun provideValues(context: Context?): List<LeaveAction> = listOf(
            LeaveAction(description = "Cancel button") { _, _ -> performCancelClick() },
            LeaveAction(description = "Pop back stack") { controller, _ ->
                runOnUiThread { controller.popBackStack() }
            },
            LeaveAction(description = "Back pressed dispatcher") { _, owner ->
                runOnUiThread { owner?.onBackPressedDispatcher?.onBackPressed() }
            }
        )
    }

    private fun BluetoothPermissionSettingsScreenRule.setNavContent() {
        setContent {
            controller = prepareController(LocalContext.current)
            onBackPressedDispatcherOwner = LocalOnBackPressedDispatcherOwner.current
            Render()
        }
    }

    private fun BluetoothPermissionSettingsScreenRule.enterPermissionSettings() {
        onNode(hasText(ENTER_HOLDER_JOURNEY) and hasClickAction()).performClick()
        waitForIdle()
        onNode(hasText(OPEN_PERMISSION_SETTINGS) and hasClickAction()).performClick()
        waitUntil {
            controller.currentDestination?.hasRoute<BluetoothPermissionSettingsRoute>() == true
        }
        waitForIdle()
    }

    @Composable
    private fun Render() {
        CompositionLocalProvider(LocalMetroViewModelFactory provides viewModelFactory) {
            GdsTheme {
                NavHost(
                    navController = controller,
                    startDestination = START_DESTINATION
                ) {
                    composable(START_DESTINATION) {
                        Button(onClick = { controller.navigate(HolderRoutes) }) {
                            Text(ENTER_HOLDER_JOURNEY)
                        }
                    }

                    composable<HolderRoutes> {
                        Button(
                            onClick = {
                                controller.navigateToBluetoothPermissionSettings {
                                    popUpTo<HolderRoutes> { inclusive = true }
                                }
                            }
                        ) { Text(OPEN_PERMISSION_SETTINGS) }
                    }

                    configureBluetoothPermissionSettings()
                }
            }
        }
    }

    private companion object {
        const val START_DESTINATION = "Unit test"
        const val ENTER_HOLDER_JOURNEY = "Enter holder journey"
        const val OPEN_PERMISSION_SETTINGS = "Open permission settings"
    }
}

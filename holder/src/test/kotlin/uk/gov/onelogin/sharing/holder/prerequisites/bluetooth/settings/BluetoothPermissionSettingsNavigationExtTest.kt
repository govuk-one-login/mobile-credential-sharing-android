package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings

import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.navigation.NavController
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
import uk.gov.logging.analytics.FakeAnalyticsLogger
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.core.MainDispatcherRule
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsNavigationExt.configureBluetoothPermissionSettings
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsNavigationExt.navigateToBluetoothPermissionSettings
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.prerequisites.usecases.ResolveHolderPrerequisiteAction
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.prerequisites.api.state.BluetoothState
import uk.gov.onelogin.sharing.prerequisites.impl.MissingPrerequisites
import uk.gov.onelogin.sharing.prerequisites.permissions.FakePermissionChecker

@RunWith(RobolectricTestParameterInjector::class)
class BluetoothPermissionSettingsNavigationExtTest {

    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = BluetoothPermissionSettingsScreenRule()

    private lateinit var controller: TestNavHostController

    private var hasNavigatedToBluetoothPermissionSettings = false

    private val initialHolderState: HolderSessionState by lazy {
        HolderSessionState.Preflight(
            missingPrerequisites = listOf(
                MissingPrerequisites.Bluetooth(BluetoothState.PermissionDeniedPermanently)
            )
        ) {}
    }
    private val holderState by lazy {
        MutableStateFlow(initialHolderState)
    }
    private val orchestrator by lazy {
        FakeOrchestrator(initialHolderState = holderState)
    }

    private val logger = MemorisedLogger()

    private val analyticsLogger by lazy {
        FakeAnalyticsLogger()
    }

    private val resolver by lazy {
        ResolveHolderPrerequisiteAction(
            logger = logger,
            orchestrator = orchestrator,
            permissionChecker = FakePermissionChecker()
        )
    }

    private val viewModel by lazy {
        BluetoothPermissionSettingsViewModel(
            analyticsLogger = analyticsLogger,
            orchestrator = orchestrator,
            resolver = resolver,
            dispatcher = dispatcherRule.testDispatcher
        )
    }

    private val viewModelFactory = object : MetroViewModelFactory() {
        override val viewModelProviders: Map<KClass<out ViewModel>, () -> ViewModel>
            get() = mapOf(BluetoothPermissionSettingsViewModel::class to { viewModel })

        override val assistedFactoryProviders:
            Map<KClass<out ViewModel>, () -> ViewModelAssistedFactory>
            get() = emptyMap()

        override val manualAssistedFactoryProviders:
            Map<KClass<out ManualViewModelAssistedFactory>, () -> ManualViewModelAssistedFactory>
            get() = emptyMap()
    }

    private val onDestinationChangedListener = NavController.OnDestinationChangedListener {
            controller,
            _,
            _
        ->

        try {
            controller.currentBackStackEntry?.toRoute<BluetoothPermissionSettingsRoute>()
            hasNavigatedToBluetoothPermissionSettings = true
        } catch (ignored: Exception) {
        }
    }

    @Test
    fun `Bluetooth permission settings screen exists in the navigation graph`() = runTest {
        composeTestRule.run {
            setNavContent()
            navigateToPermissionSettings()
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
            val backPressedDispatcherOwner = setNavContent()
            navigateToPermissionSettings()
            assertTitleIsDisplayed()
            assertBodyIsDisplayed()
            assertButtonsAreDisplayed()

            action.perform(this, controller, backPressedDispatcherOwner)

            waitUntil("Did not leave the permission settings screen via $action") {
                controller.currentBackStackEntry?.destination?.route == START_DESTINATION
            }
            assertTitleDoesNotExist()
        }
    }

    data class LeaveAction(
        val description: String,
        val perform: BluetoothPermissionSettingsScreenRule.(
            controller: TestNavHostController,
            backPressedDispatcherOwner: () -> OnBackPressedDispatcherOwner?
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
                runOnUiThread { owner()?.onBackPressedDispatcher?.onBackPressed() }
            }
        )
    }

    private fun BluetoothPermissionSettingsScreenRule.setNavContent():
        () -> OnBackPressedDispatcherOwner? {
        var owner: OnBackPressedDispatcherOwner? = null
        setContent {
            owner = LocalOnBackPressedDispatcherOwner.current
            controller = TestNavHostController(LocalContext.current).apply {
                navigatorProvider.addNavigator(ComposeNavigator())
                navigatorProvider.addNavigator(DialogNavigator())
                addOnDestinationChangedListener(onDestinationChangedListener)
            }

            CompositionLocalProvider(LocalMetroViewModelFactory provides viewModelFactory) {
                Render()
            }
        }
        return { owner }
    }

    private fun BluetoothPermissionSettingsScreenRule.navigateToPermissionSettings() {
        onNodeWithText("Navigate").onParent().performClick()
        waitUntil { hasNavigatedToBluetoothPermissionSettings }
        waitForIdle()
    }

    @Composable
    private fun Render() {
        NavHost(
            navController = controller,
            startDestination = START_DESTINATION
        ) {
            composable(START_DESTINATION) {
                Button(
                    onClick = {
                        controller.navigateToBluetoothPermissionSettings()
                    }
                ) {
                    Text("Navigate")
                }
            }

            configureBluetoothPermissionSettings()
        }
    }

    private companion object {
        const val START_DESTINATION = "Unit test"
    }
}

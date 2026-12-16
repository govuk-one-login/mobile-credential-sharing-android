package uk.gov.onelogin.sharing.holder

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import uk.gov.onelogin.sharing.core.presentation.bluetooth.BluetoothSessionError
import uk.gov.onelogin.sharing.core.presentation.bluetooth.errorTitle
import uk.gov.onelogin.sharing.holder.HolderNavigationExtensions.navigateToBluetoothConnectionErrorRoute
import uk.gov.onelogin.sharing.holder.awaitingresolution.AwaitingVerifierResolutionNavigationExt.navigateToAwaitingVerifierResolutionScreen
import uk.gov.onelogin.sharing.holder.cancellation.HolderCancellationScreenNavigationExt.navigateToHolderUserCancellationScreen
import uk.gov.onelogin.sharing.holder.consent.HolderConsentNavigationExt.navigateToHolderConsentScreen
import uk.gov.onelogin.sharing.holder.consent.HolderConsentRoute
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorNavigationExt.navigateToBleOffHolderError
import uk.gov.onelogin.sharing.holder.error.generic.GenericHolderErrorNavigationExt.navigateToGenericHolderError
import uk.gov.onelogin.sharing.holder.error.unfulfillable.UnfulfillableErrorNavigationExt.navigateToUnfulfillableError
import uk.gov.onelogin.sharing.holder.getreadytoshare.GetReadyToShareNavigationExt.navigateToGetReadyToShare
import uk.gov.onelogin.sharing.holder.loading.LoadingNavigationExt.navigateToLoadingScreen
import uk.gov.onelogin.sharing.holder.loading.LoadingScreenType
import uk.gov.onelogin.sharing.holder.prerequisites.HolderPrerequisitesNavigationExt.navigateToHolderPrerequisitesScreen
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.TurnOnBluetoothNavigationExt.navigateToTurnOnBluetooth
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.denied.DeviceBleDeniedNavigationExt.navigateToDeviceBleDenied
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors.BleRestrictedNavigationExt.navigateToBleRestricted
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.permission.BluetoothPermissionDeniedNavigationExt.navigateToBluetoothPermissionDenied
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsNavigationExt.navigateToBluetoothPermissionSettings
import uk.gov.onelogin.sharing.holder.qrcode.QrCodeNavigationExt.navigateToQrCodeScreen
import uk.gov.onelogin.sharing.holder.qrcode.QrCodeRoute
import uk.gov.onelogin.sharing.holder.success.HolderSuccessNavigationExt.navigateToHolderSuccessScreen
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.Failed.FailureReason.BLUETOOTH_CONNECTION_ERROR
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.Failed.FailureReason.BLUETOOTH_RESTRICTED
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.Failed.FailureReason.BLUETOOTH_TURNED_OFF
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.Failed.FailureReason.GENERIC
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.SuccessReason
import uk.gov.onelogin.sharing.orchestration.holder.session.ProgressPresentation

/**
 * Creates a [LaunchedEffect] that monitors the [holderSessionState].
 *
 * These states map to [NavHostController] extension functions, controlling the screen displayed
 * to the User.
 *
 * @see convertSessionStateToNavigation
 */
@Composable
fun MonitorHolderSessionState(
    holderSessionState: StateFlow<HolderSessionState>,
    navController: NavHostController,
    context: Context = LocalContext.current
) {
    LaunchedEffect(Unit) {
        holderSessionState
            .ignoreConsentUpdates()
            .map { state ->
                convertSessionStateToNavigation(
                    context,
                    navController,
                    state
                )
            }.collect { navigationFunction ->
                navigationFunction()
            }
    }
}

/**
 * Converts the provided [state] into a navigation action by wrapping a [NavHostController]
 * extension function.
 *
 * Using this function tightly binds app navigation to the [HolderSessionState]. As in,
 * changes to the [state] update the current location of the User withing the holder app journey.
 *
 * The reason for doing this is due to the [HolderSessionState] acting as the User's current
 * position within the journey as a form of state machine.
 *
 * @return An anonymous function that calls [NavHostController] extension functions. Invoke the
 * returned value to perform navigation.
 */

@Suppress("LongMethod", "CyclomaticComplexMethod")
internal suspend fun convertSessionStateToNavigation(
    context: Context,
    navController: NavHostController,
    state: HolderSessionState,
    dispatcher: CoroutineDispatcher = Dispatchers.Default
): () -> Unit = withContext(dispatcher) {
    val exitJourneyOptions: NavOptionsBuilder.() -> Unit = {
        popUpTo<HolderRoutes> {
            inclusive = true
        }
    }

    val isOnQrScreen: () -> Boolean = {
        navController.currentDestination?.route == QrCodeRoute::class.qualifiedName
    }

    val loadingNavigation: (
        ProgressPresentation,
        NavOptionsBuilder.() -> Unit
    ) -> () -> Unit = { presentation, popUpToOptions ->
        {
            navController.navigateToLoadingScreen(
                type = LoadingScreenType.from(presentation.phase)
            ) {
                popUpToOptions()
                launchSingleTop = true
            }
        }
    }

    when (state) {
        HolderSessionState.NotStarted -> {
            {
                if (!isOnQrScreen()) {
                    navController.navigateToHolderPrerequisitesScreen {
                        exitJourneyOptions()
                    }
                }
            }
        }

        is HolderSessionState.Preflight -> {
            convertPreflightStateToNavigation(state, navController, exitJourneyOptions)
        }

        is HolderSessionState.PresentingEngagement -> {
            {
                if (!isOnQrScreen()) {
                    navController.navigateToQrCodeScreen {
                        exitJourneyOptions()
                    }
                }
            }
        }

        is HolderSessionState.AwaitingUserConsent -> {
            {
                navController.navigateToHolderConsentScreen {
                    launchSingleTop = true
                }
            }
        }

        is HolderSessionState.AwaitingVerifierResolution -> {
            loadingNavigation(state.presentation) {
                popUpTo<HolderConsentRoute> { inclusive = true }
            }
        }

        is HolderSessionState.Complete.Failed -> {
            {
                handleHolderSessionFailure(state, navController, context)
            }
        }

        is HolderSessionState.Complete.Success -> {
            convertSuccessStateToNavigation(state, navController, exitJourneyOptions)
        }

        HolderSessionState.Complete.Cancelled -> {
            {
                navController.navigateToHolderUserCancellationScreen {
                    exitJourneyOptions()
                }
            }
        }

        is HolderSessionState.ProcessingEstablishment -> {
            loadingNavigation(state.presentation) {
                popUpTo<QrCodeRoute> { inclusive = true }
            }
        }

        is HolderSessionState.ProcessingResponse -> {
            loadingNavigation(state.presentation) {
                launchSingleTop = true
                popUpTo<HolderConsentRoute> { inclusive = true }
            }
        }

        HolderSessionState.Complete.Expired,
        HolderSessionState.ReadyToPresent,
        HolderSessionState.SendingTermination
        -> {
            // Do nothing with UI-less states
            {}
        }
    }
}

private fun convertPreflightStateToNavigation(
    state: HolderSessionState.Preflight,
    navController: NavHostController,
    exitJourneyOptions: NavOptionsBuilder.() -> Unit
): () -> Unit = when {
    state.requiresBluetoothEnabledAfterDenial() -> {
        {
            navController.navigateToDeviceBleDenied {
                exitJourneyOptions()
            }
        }
    }

    state.requiresBluetoothEnabled() -> {
        {
            navController.navigateToTurnOnBluetooth {
                exitJourneyOptions()
            }
        }
    }

    state.requiresBluetoothPermissionFromSettings() -> {
        {
            navController.navigateToBluetoothPermissionSettings {
                exitJourneyOptions()
            }
        }
    }

    state.requiresBluetoothPermission() -> {
        {
            navController.navigateToBluetoothPermissionDenied {
                exitJourneyOptions()
            }
        }
    }

    else -> {
        {
            navController.navigateToGetReadyToShare {
                exitJourneyOptions()
            }
        }
    }
}

private fun handleHolderSessionFailure(
    state: HolderSessionState.Complete.Failed,
    navController: NavHostController,
    context: Context
) {
    when (state.analyseFailureReason()) {
        BLUETOOTH_CONNECTION_ERROR -> {
            navController.navigateToBluetoothConnectionErrorRoute(
                errorTitle(
                    context,
                    BluetoothSessionError.BluetoothConnectionError
                )
            )
        }

        BLUETOOTH_RESTRICTED -> {
            navController.navigateToBleRestricted {
                popUpTo<HolderRoutes> {
                    inclusive = true
                }
            }
        }

        BLUETOOTH_TURNED_OFF -> {
            navController.navigateToBleOffHolderError(
                {
                    popUpTo<HolderRoutes> {
                        inclusive = true
                    }
                }
            )
        }

        GENERIC -> {
            navController.navigateToGenericHolderError {
                popUpTo<HolderRoutes> {
                    inclusive = true
                }
            }
        }
    }
}

private fun convertSuccessStateToNavigation(
    state: HolderSessionState.Complete.Success,
    navController: NavHostController,
    exitJourneyOptions: NavOptionsBuilder.() -> Unit
): () -> Unit = when (state.successReason) {
    // DCMAW-24155: Update to use specific route
    SuccessReason.UnfulfillableRequest -> {
        {
            navController.navigateToUnfulfillableError {
                exitJourneyOptions()
            }
        }
    }

    SuccessReason.Denied -> {
        {
            navController.navigateToHolderSuccessScreen(immediatelyReset = true) {
                exitJourneyOptions()
            }
        }
    }

    SuccessReason.Approved -> {
        {
            navController.navigateToAwaitingVerifierResolutionScreen {
                exitJourneyOptions()
                launchSingleTop = true
            }
        }
    }
}

/**
 * Drops consecutive [HolderSessionState.AwaitingUserConsent] states, as these only update the
 * content of the consent screen. Navigating again would dismiss anything shown on top on top if it,
 * e.g. the cancellation dialog.
 */
internal fun Flow<HolderSessionState>.ignoreConsentUpdates(): Flow<HolderSessionState> =
    distinctUntilChanged { old, new ->
        old is HolderSessionState.AwaitingUserConsent &&
            new is HolderSessionState.AwaitingUserConsent
    }

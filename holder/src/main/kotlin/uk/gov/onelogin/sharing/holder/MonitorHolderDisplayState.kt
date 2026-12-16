package uk.gov.onelogin.sharing.holder

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import uk.gov.onelogin.sharing.core.presentation.bluetooth.BluetoothSessionError
import uk.gov.onelogin.sharing.core.presentation.bluetooth.errorTitle
import uk.gov.onelogin.sharing.holder.HolderNavigationExtensions.navigateToBluetoothConnectionErrorRoute
import uk.gov.onelogin.sharing.holder.awaitingresolution.AwaitingVerifierResolutionNavigationExt.navigateToAwaitingVerifierResolutionScreen
import uk.gov.onelogin.sharing.holder.cancellation.HolderCancellationScreenNavigationExt.navigateToHolderUserCancellationScreen
import uk.gov.onelogin.sharing.holder.consent.HolderConsentNavigationExt.navigateToHolderConsentScreen
import uk.gov.onelogin.sharing.holder.consent.HolderConsentRoute
import uk.gov.onelogin.sharing.holder.error.generic.GenericHolderErrorNavigationExt.navigateToGenericHolderError
import uk.gov.onelogin.sharing.holder.error.unfulfillable.UnfulfillableErrorNavigationExt.navigateToUnfulfillableError
import uk.gov.onelogin.sharing.holder.getreadytoshare.GetReadyToShareNavigationExt.navigateToGetReadyToShare
import uk.gov.onelogin.sharing.holder.loading.LoadingNavigationExt.navigateToLoadingScreen
import uk.gov.onelogin.sharing.holder.loading.LoadingScreenType
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.TurnOnBluetoothNavigationExt.navigateToTurnOnBluetooth
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.denied.DeviceBleDeniedNavigationExt.navigateToDeviceBleDenied
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors.BleRestrictedNavigationExt.navigateToBleRestricted
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.permission.BluetoothPermissionDeniedNavigationExt.navigateToBluetoothPermissionDenied
import uk.gov.onelogin.sharing.holder.qrcode.QrCodeNavigationExt.navigateToQrCodeScreen
import uk.gov.onelogin.sharing.holder.qrcode.QrCodeRoute
import uk.gov.onelogin.sharing.holder.success.HolderSuccessNavigationExt.navigateToHolderSuccessScreen
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderFailureKind
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderPresentation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderResolution

/** Navigates when the destination changes. Screens observe content updates on the same flow. */
@Composable
fun MonitorHolderDisplayState(
    holderDisplayState: StateFlow<HolderDisplayState>,
    navController: NavHostController,
    context: Context = LocalContext.current
) {
    LaunchedEffect(holderDisplayState, navController, context) {
        holderDisplayState
            .map { it.presentation.destination() }
            .distinctUntilChanged()
            .collect { destination -> destination.navigate(context, navController) }
    }
}

internal enum class HolderDestination {
    Idle,
    GetReady,
    TurnOnBluetooth,
    DeviceBleDenied,
    BluetoothPermissionDenied,
    QrCode,
    Consent,
    GettingDetails,
    SharingDetails,
    Approved,
    Denied,
    Unfulfillable,
    Cancelled,
    GenericError,
    BluetoothRestricted,
    BluetoothDisconnected;

    @Suppress("CyclomaticComplexMethod", "LongMethod")
    fun navigate(context: Context, navController: NavHostController) {
        val exitJourneyOptions: NavOptionsBuilder.() -> Unit = {
            popUpTo<HolderRoutes> { inclusive = true }
        }

        when (this) {
            Idle -> Unit

            GetReady -> navController.navigateToGetReadyToShare(exitJourneyOptions)

            TurnOnBluetooth -> navController.navigateToTurnOnBluetooth(exitJourneyOptions)

            DeviceBleDenied -> navController.navigateToDeviceBleDenied(exitJourneyOptions)

            BluetoothPermissionDenied -> navController.navigateToBluetoothPermissionDenied(
                exitJourneyOptions
            )

            QrCode -> {
                val currentRoute = navController.currentDestination?.route
                if (currentRoute != QrCodeRoute::class.qualifiedName) {
                    navController.navigateToQrCodeScreen(exitJourneyOptions)
                }
            }

            Consent -> navController.navigateToHolderConsentScreen { launchSingleTop = true }

            GettingDetails -> navController.navigateToLoadingScreen(
                LoadingScreenType.GettingDetails
            ) {
                popUpTo<QrCodeRoute> { inclusive = true }
                launchSingleTop = true
            }

            SharingDetails -> navController.navigateToLoadingScreen(
                LoadingScreenType.SharingDetails
            ) {
                popUpTo<HolderConsentRoute> { inclusive = true }
                launchSingleTop = true
            }

            Approved -> navController.navigateToAwaitingVerifierResolutionScreen {
                exitJourneyOptions()
                launchSingleTop = true
            }

            Denied -> navController.navigateToHolderSuccessScreen(
                immediatelyReset = true,
                options = exitJourneyOptions
            )

            Unfulfillable -> navController.navigateToUnfulfillableError(exitJourneyOptions)

            Cancelled -> navController.navigateToHolderUserCancellationScreen(exitJourneyOptions)

            GenericError -> navController.navigateToGenericHolderError(exitJourneyOptions)

            BluetoothRestricted -> navController.navigateToBleRestricted(exitJourneyOptions)

            BluetoothDisconnected -> navController.navigateToBluetoothConnectionErrorRoute(
                errorTitle(context, BluetoothSessionError.BluetoothConnectionError)
            )
        }
    }
}

internal fun HolderPresentation.destination(): HolderDestination = when (this) {
    HolderPresentation.Idle -> HolderDestination.Idle

    is HolderPresentation.Readiness -> when {
        requiresBluetoothEnabledAfterDenial() -> HolderDestination.DeviceBleDenied
        requiresBluetoothEnabled() -> HolderDestination.TurnOnBluetooth
        requiresBluetoothPermission() -> HolderDestination.BluetoothPermissionDenied
        else -> HolderDestination.GetReady
    }

    is HolderPresentation.Engagement -> HolderDestination.QrCode

    is HolderPresentation.Consent -> HolderDestination.Consent

    is HolderPresentation.Progress -> when (LoadingScreenType.from(presentation.phase)) {
        LoadingScreenType.GettingDetails -> HolderDestination.GettingDetails
        LoadingScreenType.SharingDetails -> HolderDestination.SharingDetails
    }

    is HolderPresentation.Resolution -> outcome.destination()
}

private fun HolderResolution.destination(): HolderDestination = when (this) {
    HolderResolution.Approved -> HolderDestination.Approved

    HolderResolution.Denied -> HolderDestination.Denied

    HolderResolution.UnfulfillableRequest -> HolderDestination.Unfulfillable

    HolderResolution.Cancelled -> HolderDestination.Cancelled

    is HolderResolution.Failure -> when (kind) {
        HolderFailureKind.Generic -> HolderDestination.GenericError
        HolderFailureKind.BluetoothRestricted -> HolderDestination.BluetoothRestricted
        HolderFailureKind.BluetoothDisconnected -> HolderDestination.BluetoothDisconnected
    }
}

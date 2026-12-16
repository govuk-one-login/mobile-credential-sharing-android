package uk.gov.onelogin.sharing.holder.navigation

import android.content.Context
import androidx.navigation.NavController
import androidx.navigation.NavOptionsBuilder
import uk.gov.onelogin.sharing.core.presentation.bluetooth.BluetoothSessionError
import uk.gov.onelogin.sharing.core.presentation.bluetooth.errorTitle
import uk.gov.onelogin.sharing.holder.HolderNavigationExtensions.navigateToBluetoothConnectionErrorRoute
import uk.gov.onelogin.sharing.holder.HolderRoutes
import uk.gov.onelogin.sharing.holder.awaitingresolution.AwaitingVerifierResolutionNavigationExt.navigateToAwaitingVerifierResolutionScreen
import uk.gov.onelogin.sharing.holder.cancellation.HolderCancellationScreenNavigationExt.navigateToHolderUserCancellationScreen
import uk.gov.onelogin.sharing.holder.consent.HolderConsentNavigationExt.navigateToHolderConsentScreen
import uk.gov.onelogin.sharing.holder.consent.HolderConsentRoute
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
import uk.gov.onelogin.sharing.holder.qrcode.QrCodeNavigationExt.navigateToQrCodeScreen
import uk.gov.onelogin.sharing.holder.success.HolderSuccessNavigationExt.navigateToHolderSuccessScreen
import uk.gov.onelogin.sharing.orchestration.holder.session.ProgressPresentation

/**
 * [SharingNavigation] backed by a [NavController].
 *
 * Every function must be called on the main thread.
 */
class NavControllerSharingNavigation(
    private val navController: NavController,
    private val context: Context
) : SharingNavigation {

    private val exitJourney: NavOptionsBuilder.() -> Unit = {
        popUpTo<HolderRoutes> { inclusive = true }
    }

    override fun navigateToLoading() {
        navController.navigateToLoadingScreen(
            type = LoadingScreenType.from(ProgressPresentation.SharingDetails.phase)
        ) {
            popUpTo<HolderConsentRoute> { inclusive = true }
            launchSingleTop = true
        }
    }

    override fun navigateToPrerequisites() {
        navController.navigateToHolderPrerequisitesScreen { exitJourney() }
    }

    override fun navigateToConsent() {
        navController.navigateToHolderConsentScreen { launchSingleTop = true }
    }

    override fun navigateToBleDenied() {
        navController.navigateToDeviceBleDenied { exitJourney() }
    }

    override fun navigateToTurnOnBluetooth() {
        navController.navigateToTurnOnBluetooth { exitJourney() }
    }

    override fun navigateToBluetoothPermissionDenied() {
        navController.navigateToBluetoothPermissionDenied { exitJourney() }
    }

    override fun navigateToBluetoothConnectionError() {
        navController.navigateToBluetoothConnectionErrorRoute(
            errorTitle(context, BluetoothSessionError.BluetoothConnectionError)
        )
    }

    override fun navigateToBleRestricted() {
        navController.navigateToBleRestricted { exitJourney() }
    }

    override fun navigateToGenericError() {
        navController.navigateToGenericHolderError { exitJourney() }
    }

    override fun navigateToUserCancellation() {
        navController.navigateToHolderUserCancellationScreen { exitJourney() }
    }

    override fun navigateToUnfulfillableError() {
        navController.navigateToUnfulfillableError { exitJourney() }
    }

    override fun navigateToSuccess() {
        navController.navigateToHolderSuccessScreen(immediatelyReset = true) { exitJourney() }
    }

    override fun navigateToAwaitingResolution() {
        navController.navigateToAwaitingVerifierResolutionScreen {
            exitJourney()
            launchSingleTop = true
        }
    }

    override fun navigateToQrCode() {
        navController.navigateToQrCodeScreen { exitJourney() }
    }

    override fun navigateToGetReadyToShare() {
        navController.navigateToGetReadyToShare { exitJourney() }
    }
}

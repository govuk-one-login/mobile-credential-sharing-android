package uk.gov.onelogin.sharing.holder

import androidx.annotation.Keep
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.navigation
import kotlinx.serialization.Serializable
import uk.gov.onelogin.sharing.core.presentation.bluetooth.BtConnectionErrorRoute.Companion.configureBluetoothConnectionErrorRoute
import uk.gov.onelogin.sharing.holder.awaitingresolution.AwaitingVerifierResolutionNavigationExt.configureAwaitingVerifierResolutionScreen
import uk.gov.onelogin.sharing.holder.cancellation.HolderCancellationScreenNavigationExt.configureHolderUserCancellationScreen
import uk.gov.onelogin.sharing.holder.cancellation.dialog.HolderCancellationDialogNavigationExt.configureHolderUserCancellationDialog
import uk.gov.onelogin.sharing.holder.consent.HolderConsentNavigationExt.configureHolderConsentScreen
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorNavigationExt.configureBleOffHolderError
import uk.gov.onelogin.sharing.holder.error.generic.GenericHolderErrorNavigationExt.configureGenericHolderError
import uk.gov.onelogin.sharing.holder.error.unfulfillable.UnfulfillableErrorNavigationExt.configureUnfulfillableErrorRoute
import uk.gov.onelogin.sharing.holder.getreadytoshare.GetReadyToShareNavigationExt.configureGetReadyToShare
import uk.gov.onelogin.sharing.holder.loading.LoadingNavigationExt.configureLoadingScreen
import uk.gov.onelogin.sharing.holder.prerequisites.HolderPrerequisitesNavigationExt.configureHolderPrerequisitesScreen
import uk.gov.onelogin.sharing.holder.prerequisites.HolderPrerequisitesRoute
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.TurnOnBluetoothNavigationExt.configureTurnOnBluetooth
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.denied.DeviceBleDeniedNavigationExt.configureDeviceBleDenied
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors.BleRestrictedNavigationExt.configureBleRestricted
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.permission.BluetoothPermissionDeniedNavigationExt.configureBluetoothPermissionDenied
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsNavigationExt.configureBluetoothPermissionSettings
import uk.gov.onelogin.sharing.holder.qrcode.QrCodeNavigationExt.configureQrCodeScreen
import uk.gov.onelogin.sharing.holder.success.HolderSuccessNavigationExt.configureHolderSuccessScreen

@Keep
@Serializable
data object HolderRoutes {
    fun NavController.navigateToHolderJourney(options: NavOptionsBuilder.() -> Unit = {}) =
        navigate(HolderRoutes, options)

    fun NavGraphBuilder.configureHolderRoutes() {
        navigation<HolderRoutes>(startDestination = HolderPrerequisitesRoute) {
            configureHolderPrerequisitesScreen()
            configureGenericHolderError()
            configureGetReadyToShare()
            configureTurnOnBluetooth()
            configureBleOffHolderError()
            configureQrCodeScreen()
            configureBleRestricted()
            configureBluetoothPermissionDenied()
            configureBluetoothPermissionSettings()
            configureDeviceBleDenied()
            configureHolderConsentScreen()
            configureLoadingScreen()
            configureBluetoothConnectionErrorRoute()
            configureAwaitingVerifierResolutionScreen()
            configureHolderSuccessScreen()
            configureHolderUserCancellationDialog()
            configureHolderUserCancellationScreen()
            configureUnfulfillableErrorRoute()
        }
    }
}

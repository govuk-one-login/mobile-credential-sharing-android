package uk.gov.onelogin.sharing.holder

import androidx.annotation.Keep
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.navigation
import kotlinx.serialization.Serializable
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.core.presentation.bluetooth.BtConnectionErrorRoute.Companion.configureBluetoothConnectionErrorRoute
import uk.gov.onelogin.sharing.holder.awaitingresolution.AwaitingVerifierResolutionNavigationExt.configureAwaitingVerifierResolutionScreen
import uk.gov.onelogin.sharing.holder.cancellation.HolderCancellationScreenNavigationExt.configureHolderUserCancellationScreen
import uk.gov.onelogin.sharing.holder.cancellation.dialog.HolderCancellationDialogNavigationExt.configureHolderUserCancellationDialog
import uk.gov.onelogin.sharing.holder.consent.HolderConsentNavigationExt.configureHolderConsentScreen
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
import uk.gov.onelogin.sharing.holder.qrcode.QrCodeNavigationExt.configureQrCodeScreen
import uk.gov.onelogin.sharing.holder.success.HolderSuccessNavigationExt.configureHolderSuccessScreen
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.prerequisites.api.usecases.ResolvePrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.usecases.RetryPrerequisitesNavigator

@Keep
@Serializable
data object HolderRoutes {
    fun NavController.navigateToHolderJourney(options: NavOptionsBuilder.() -> Unit = {}) =
        navigate(HolderRoutes, options)

    fun NavGraphBuilder.configureHolderRoutes(dependencies: HolderDependencies) {
        this.configureHolderRoutes(
            dependencies.analyticsLogger,
            dependencies.orchestrator,
            dependencies.resolvePrerequisiteAction,
            dependencies.retryPrerequisitesNavigator
        )
    }

    fun NavGraphBuilder.configureHolderRoutes(
        analyticsLogger: AnalyticsLogger,
        orchestrator: Orchestrator.Holder,
        resolvePrerequisiteAction: ResolvePrerequisiteAction<HolderSessionState>,
        retryPrerequisitesNavigator: RetryPrerequisitesNavigator<HolderSessionState>
    ) {
        val viewModelFactory = HolderViewModelFactory(
            orchestrator = orchestrator,
            analyticsLogger = analyticsLogger,
            resolvePrerequisiteAction = resolvePrerequisiteAction,
            retryPrerequisitesNavigator = retryPrerequisitesNavigator
        )
        navigation<HolderRoutes>(startDestination = HolderPrerequisitesRoute) {
            configureHolderPrerequisitesScreen()
            configureGenericHolderError(viewModelFactory)
            configureGetReadyToShare(viewModelFactory)
            configureTurnOnBluetooth(viewModelFactory)
            configureQrCodeScreen(viewModelFactory)
            configureBleRestricted(viewModelFactory)
            configureBluetoothPermissionDenied(viewModelFactory)
            configureDeviceBleDenied(viewModelFactory)
            configureHolderConsentScreen(viewModelFactory)
            configureLoadingScreen(viewModelFactory)
            configureBluetoothConnectionErrorRoute()
            configureAwaitingVerifierResolutionScreen()
            configureHolderSuccessScreen(viewModelFactory)
            configureHolderUserCancellationDialog(viewModelFactory)
            configureHolderUserCancellationScreen(viewModelFactory)
            configureUnfulfillableErrorRoute(viewModelFactory)
        }
    }
}

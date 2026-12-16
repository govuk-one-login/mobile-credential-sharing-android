package uk.gov.onelogin.sharing.holder

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import dev.zacsweers.metrox.viewmodel.metroViewModel
import uk.gov.onelogin.sharing.core.presentation.bluetooth.BluetoothConnectionErrorScreen
import uk.gov.onelogin.sharing.core.presentation.bluetooth.BtConnectionErrorRoute
import uk.gov.onelogin.sharing.holder.error.ErrorScreenTemplateViewModel

object HolderNavigationExtensions {

    fun NavController.navigateToBluetoothConnectionErrorRoute(title: String) =
        navigate(BtConnectionErrorRoute(title)) {
            popUpTo<HolderRoutes> {
                inclusive = false
            }
        }

    internal fun NavGraphBuilder.configureHolderBluetoothConnectionError() {
        composable<BtConnectionErrorRoute> { entry ->
            val route = entry.toRoute<BtConnectionErrorRoute>()
            val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            val viewModel = metroViewModel<ErrorScreenTemplateViewModel>()
            val requestExit = rememberHolderExit {
                viewModel.dismiss()
                backDispatcher?.onBackPressed()
            }

            BluetoothConnectionErrorScreen(title = route.title, onTryAgainClick = requestExit)
        }
    }
}

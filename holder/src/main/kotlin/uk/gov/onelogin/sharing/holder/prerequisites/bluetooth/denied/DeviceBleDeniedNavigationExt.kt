package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.denied

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable

object DeviceBleDeniedNavigationExt {
    fun NavController.navigateToDeviceBleDenied(options: NavOptionsBuilder.() -> Unit = {}) =
        navigate(DeviceBleDeniedRoute, options)

    internal fun NavGraphBuilder.configureDeviceBleDenied(
        viewModelFactory: ViewModelProvider.Factory
    ) {
        composable<DeviceBleDeniedRoute> {
            val backPressDispatcher = LocalOnBackPressedDispatcherOwner.current
            DeviceBleDeniedScreen(
                modifier = Modifier.fillMaxSize(),
                viewModel = viewModel(factory = viewModelFactory),
                onCancel = {
                    backPressDispatcher
                        ?.onBackPressedDispatcher
                        ?.onBackPressed()
                }
            )
        }
    }
}

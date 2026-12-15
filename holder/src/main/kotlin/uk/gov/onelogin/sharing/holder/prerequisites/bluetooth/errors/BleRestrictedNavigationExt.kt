package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable

object BleRestrictedNavigationExt {
    fun NavController.navigateToBleRestricted(options: NavOptionsBuilder.() -> Unit = {}) =
        navigate(BleRestrictedRoute, options)

    internal fun NavGraphBuilder.configureBleRestricted(
        viewModelFactory: ViewModelProvider.Factory
    ) {
        composable<BleRestrictedRoute> {
            val backPressDispatcher = LocalOnBackPressedDispatcherOwner.current
            BleRestrictedScreen(
                modifier = Modifier.fillMaxSize(),
                viewModel = viewModel(factory = viewModelFactory),
                onGoBackToDocuments = {
                    backPressDispatcher
                        ?.onBackPressedDispatcher
                        ?.onBackPressed()
                }
            )
        }
    }
}

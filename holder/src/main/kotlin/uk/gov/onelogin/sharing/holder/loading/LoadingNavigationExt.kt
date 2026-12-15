package uk.gov.onelogin.sharing.holder.loading

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute

object LoadingNavigationExt {
    fun NavController.navigateToLoadingScreen(
        type: LoadingScreenType,
        options: NavOptionsBuilder.() -> Unit = {}
    ) = navigate(LoadingRoute(type), options)

    internal fun NavGraphBuilder.configureLoadingScreen(
        viewModelFactory: ViewModelProvider.Factory
    ) {
        composable<LoadingRoute> { backStackEntry ->
            LoadingScreen(
                type = backStackEntry.toRoute<LoadingRoute>().type,
                viewModel = viewModel(factory = viewModelFactory)
            )
        }
    }
}

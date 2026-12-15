package uk.gov.onelogin.sharing.holder.error.unfulfillable

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable
import uk.gov.onelogin.sharing.holder.HolderRoutes

object UnfulfillableErrorNavigationExt {
    fun NavController.navigateToUnfulfillableError(
        options: NavOptionsBuilder.() -> Unit = {
            popUpTo<HolderRoutes> {
                inclusive = true
            }
        }
    ) = navigate(UnfulfillableErrorRoute, options)

    fun NavGraphBuilder.configureUnfulfillableErrorRoute(
        viewModelFactory: ViewModelProvider.Factory
    ) {
        composable<UnfulfillableErrorRoute> {
            UnfulfillableErrorScreen(
                viewModel = viewModel(factory = viewModelFactory),
                errorTemplateViewModel = viewModel(factory = viewModelFactory)
            )
        }
    }
}

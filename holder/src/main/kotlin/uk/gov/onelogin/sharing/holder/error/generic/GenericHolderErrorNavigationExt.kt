package uk.gov.onelogin.sharing.holder.error.generic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable

object GenericHolderErrorNavigationExt {
    fun NavController.navigateToGenericHolderError(options: NavOptionsBuilder.() -> Unit = {}) =
        navigate(GenericHolderErrorRoute, options)

    internal fun NavGraphBuilder.configureGenericHolderError(
        viewModelFactory: ViewModelProvider.Factory
    ) {
        composable<GenericHolderErrorRoute> {
            GenericHolderErrorScreen(
                modifier = Modifier.fillMaxSize(),
                viewModel = viewModel(factory = viewModelFactory),
                errorTemplateViewModel = viewModel(factory = viewModelFactory)
            )
        }
    }
}

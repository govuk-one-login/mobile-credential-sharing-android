package uk.gov.onelogin.sharing.holder.error.generic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable
import dev.zacsweers.metrox.viewmodel.metroViewModel

object GenericHolderErrorNavigationExt {
    fun NavController.navigateToGenericHolderError(options: NavOptionsBuilder.() -> Unit = {}) =
        navigate(GenericHolderErrorRoute, options)

    internal fun NavGraphBuilder.configureGenericHolderError() {
        composable<GenericHolderErrorRoute> {
            GenericHolderErrorScreen(
                modifier = Modifier.fillMaxSize(),
                viewModel = metroViewModel(),
                errorTemplateViewModel = metroViewModel()
            )
        }
    }
}

package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable

object TurnOnBluetoothNavigationExt {
    fun NavController.navigateToTurnOnBluetooth(options: NavOptionsBuilder.() -> Unit = {}) =
        navigate(TurnOnBluetoothRoute, options)

    internal fun NavGraphBuilder.configureTurnOnBluetooth(
        viewModelFactory: ViewModelProvider.Factory
    ) {
        composable<TurnOnBluetoothRoute> {
            TurnOnBluetoothScreen(
                modifier = Modifier.fillMaxSize(),
                viewModel = viewModel(factory = viewModelFactory)
            )
        }
    }
}

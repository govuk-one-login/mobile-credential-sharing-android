package uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable

object BleConnectionErrorNavigationExt {
    fun NavController.navigateToBleConnectionError(options: NavOptionsBuilder.() -> Unit = {}) =
        navigate(BleConnectionErrorRoute, options)

    internal fun NavGraphBuilder.configureBleConnectionError() {
        composable<BleConnectionErrorRoute> {
            val backPressOwner = LocalOnBackPressedDispatcherOwner.current
            BleConnectionErrorScreen(
                modifier = Modifier.fillMaxSize(),
                onExitJourney = { backPressOwner?.onBackPressedDispatcher?.onBackPressed() }
            )
        }
    }
}

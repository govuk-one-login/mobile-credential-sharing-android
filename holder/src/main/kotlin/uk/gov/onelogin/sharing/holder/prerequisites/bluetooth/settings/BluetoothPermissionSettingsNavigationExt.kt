package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable

object BluetoothPermissionSettingsNavigationExt {
    fun NavController.navigateToBluetoothPermissionSettings(
        options: NavOptionsBuilder.() -> Unit = {}
    ) = navigate(BluetoothPermissionSettingsRoute, options)

    internal fun NavGraphBuilder.configureBluetoothPermissionSettings() {
        composable<BluetoothPermissionSettingsRoute> {
            val backPressDispatcher = LocalOnBackPressedDispatcherOwner.current
            BluetoothPermissionSettingsScreen(
                modifier = Modifier.fillMaxSize(),
                onCancel = {
                    backPressDispatcher
                        ?.onBackPressedDispatcher
                        ?.onBackPressed()
                }
            )
        }
    }
}

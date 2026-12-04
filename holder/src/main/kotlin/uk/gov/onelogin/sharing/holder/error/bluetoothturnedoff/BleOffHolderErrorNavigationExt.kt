package uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable

object BleOffHolderErrorNavigationExt {
    fun NavController.navigateToBleOffHolderError(
        string: String,
        options: NavOptionsBuilder.() -> Unit = {}) =
        navigate(BleOffHolderErrorRoute, options)

    internal fun NavGraphBuilder.configureBleOffHolderError() {
        composable<BleOffHolderErrorRoute> {
            BleOffHolderErrorScreen(modifier = Modifier.fillMaxSize())
        }
    }
}

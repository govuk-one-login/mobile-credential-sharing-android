package uk.gov.onelogin.sharing.holder.qrcode

import android.app.Activity
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/**
 * Calls [onScreenCapture] whenever the User takes a screenshot whilst this composable is in the
 * composition.
 *
 * Screenshot detection is only available from Android 14 onwards
 *
 * @see <a href="https://developer.android.com/about/versions/14/features/screenshot-detection">
 * Screenshot detection</a>
 */
@Composable
internal fun ScreenCaptureEffect(onScreenCapture: () -> Unit) {
    val activity = LocalActivity.current
    val currentOnScreenCapture by rememberUpdatedState(onScreenCapture)

    if (activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        DisposableEffect(activity) {
            val unregisterCallback = activity.registerScreenCapture { currentOnScreenCapture() }
            onDispose { unregisterCallback() }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun Activity.registerScreenCapture(onScreenCapture: () -> Unit): () -> Unit {
    val callback = Activity.ScreenCaptureCallback { onScreenCapture() }
    registerScreenCaptureCallback(mainExecutor, callback)
    return { unregisterScreenCaptureCallback(callback) }
}

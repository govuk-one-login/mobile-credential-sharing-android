package uk.gov.onelogin.sharing.holder

import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
internal fun rememberHolderExit(onExit: () -> Unit): () -> Unit {
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val lifecycle = LocalLifecycleOwner.current
    val currentOnExit by rememberUpdatedState(onExit)
    val callback = remember {
        object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!isEnabled) return

                // The host receives the redispatched Back without re-entering this screen.
                isEnabled = false
                currentOnExit()
            }
        }
    }

    DisposableEffect(dispatcher, lifecycle, callback) {
        dispatcher?.addCallback(lifecycle, callback)
        onDispose(callback::remove)
    }

    return callback::handleOnBackPressed
}

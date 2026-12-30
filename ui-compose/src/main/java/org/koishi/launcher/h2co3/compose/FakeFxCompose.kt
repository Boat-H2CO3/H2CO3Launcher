package org.koishi.launcher.h2co3.compose

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3core.fakefx.beans.value.ObservableValue

private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }

/**
 * Subscribes to a fakefx [ObservableValue] from Compose.
 *
 * fakefx invalidation listeners may be fired from worker threads (e.g. Task
 * scheduler callbacks), so updates are marshalled to the main thread before
 * touching Compose state. Events are written back through the property
 * itself (single-direction subscription + event write-back).
 */
@Composable
fun <T> ObservableValue<T>.observeAsState(): State<T> {
    val source = this
    val state = remember(source) { mutableStateOf(source.value) }
    DisposableEffect(source) {
        val listener = InvalidationListener {
            val newValue = source.value
            if (Looper.myLooper() == Looper.getMainLooper()) {
                state.value = newValue
            } else {
                mainHandler.post { state.value = newValue }
            }
        }
        source.addListener(listener)
        // Re-read once after subscribing to avoid missing a concurrent change.
        state.value = source.value
        onDispose {
            source.removeListener(listener)
        }
    }
    return state
}

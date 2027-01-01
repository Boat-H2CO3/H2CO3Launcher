package org.koishi.launcher.h2co3.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import org.koishi.launcher.h2co3core.fakefx.beans.value.ChangeListener
import org.koishi.launcher.h2co3core.fakefx.beans.value.ObservableValue

/**
 * Bridges a fakefx [ObservableValue] to a cold Flow using ChangeListener.
 * fakefx ChangeListener callbacks read getValue() internally (revalidating the
 * property so consecutive changes keep notifying) and filter equals-equal values.
 * Listeners are added and removed in the collector coroutine context (the main
 * thread when collected from Compose via collectAsStateWithLifecycle), while
 * trySend from listener callbacks is thread-safe across threads.
 */
fun <T> ObservableValue<T>.asFlow(): Flow<T> {
    val source = this
    return callbackFlow {
        val listener = ChangeListener<T> { _, _, newValue ->
            trySend(newValue)
        }
        source.addListener(listener)
        // Emit current value after subscribing so no concurrent change is missed.
        trySend(source.value)
        awaitClose {
            source.removeListener(listener)
        }
    }.buffer(Channel.CONFLATED).distinctUntilChanged()
}

/**
 * Lifecycle-aware Compose subscription backed by collectAsStateWithLifecycle.
 * Preferred over DisposableEffect + Handler.post for new and migrated screens.
 */
@Composable
fun <T> ObservableValue<T>.observeAsStateWithLifecycle(
    initialValue: T = value,
    lifecycleOwner: LifecycleOwner = LocalLifecycleOwner.current
): State<T> {
    val source = this
    val flow = androidx.compose.runtime.remember(source) { source.asFlow() }
    return flow.collectAsStateWithLifecycle(
        initialValue = initialValue,
        lifecycleOwner = lifecycleOwner
    )
}

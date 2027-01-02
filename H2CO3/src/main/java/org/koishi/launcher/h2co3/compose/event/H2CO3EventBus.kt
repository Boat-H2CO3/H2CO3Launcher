package org.koishi.launcher.h2co3.compose.event

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Shared UI event bus for non-composable producers and Compose event hosts.
 * Multiple event hosts may be scoped via LocalH2EventBus.
 */
class H2CO3EventBus {

    private val _effects = MutableSharedFlow<H2CO3UiEffect>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val effects: SharedFlow<H2CO3UiEffect> = _effects.asSharedFlow()

    fun post(effect: H2CO3UiEffect) {
        _effects.tryEmit(effect)
    }
}

val LocalH2EventBus = staticCompositionLocalOf<H2CO3EventBus> { H2CO3Events.bus }

/**
 * Process-wide default entry point for Java and non-composable callers that
 * are not tied to a specific Compose subtree.
 */
object H2CO3Events {
    @JvmField
    val bus: H2CO3EventBus = H2CO3EventBus()

    @JvmStatic
    fun postAlert(
        message: String,
        title: String?,
        positiveText: String?,
        negativeText: String?,
        cancelable: Boolean,
        onPositive: Runnable?,
        onNegative: Runnable?
    ) {
        bus.post(
            H2CO3UiEffect.ShowAlert(
                message = message,
                title = title,
                positiveText = positiveText,
                negativeText = negativeText,
                cancelable = cancelable,
                onPositive = onPositive?.let { r -> { r.run() } },
                onNegative = onNegative?.let { r -> { r.run() } }
            )
        )
    }

    @JvmStatic
    fun postSnackbar(message: String) {
        bus.post(H2CO3UiEffect.ShowSnackbar(message = message))
    }
}

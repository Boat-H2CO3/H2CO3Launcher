package org.koishi.launcher.h2co3.compose.event

import androidx.compose.material3.SnackbarDuration

/**
 * One-shot UI effects emitted from non-composable callbacks (Hosts, Tasks,
 * settings actions) and rendered inside the Compose composition tree.
 */
sealed interface H2CO3UiEffect {

    data class ShowAlert(
        val message: String,
        val id: Long = System.nanoTime(),
        val title: String? = null,
        val positiveText: String? = null,
        val negativeText: String? = null,
        val cancelable: Boolean = true,
        val onPositive: (() -> Unit)? = null,
        val onNegative: (() -> Unit)? = null
    ) : H2CO3UiEffect

    data class ShowSnackbar(
        val message: String,
        val actionLabel: String? = null,
        val duration: SnackbarDuration = SnackbarDuration.Short,
        val onAction: (() -> Unit)? = null
    ) : H2CO3UiEffect
}

package org.koishi.launcher.h2co3.compose.event

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import org.koishi.launcher.h2co3library.R

/**
 * Renders queued alert dialogs (inside the composition tree, without opening a
 * separate MaterialDialog window) and snackbars from an [H2EventBus].
 * Place inside a full-size parent such as MainShellScreen's root Box.
 */
@Composable
fun H2EventHost(
    bus: H2EventBus = LocalH2EventBus.current,
    modifier: Modifier = Modifier
) {
    val dialogQueue = remember { H2DialogQueue<H2UiEffect.ShowAlert>() }
    val snackbarHostState = remember { SnackbarHostState() }
    val defaultPositive = stringResource(R.string.dialog_positive)
    val defaultNegative = stringResource(R.string.dialog_negative)

    LaunchedEffect(bus) {
        bus.effects.collect { effect ->
            when (effect) {
                is H2UiEffect.ShowAlert -> dialogQueue.enqueue(effect)
                is H2UiEffect.ShowSnackbar -> {
                    val result = snackbarHostState.showSnackbar(
                        message = effect.message,
                        actionLabel = effect.actionLabel,
                        duration = effect.duration
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        effect.onAction?.invoke()
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Bottom snackbar overlay; clicks pass through to underlying content
        // because SnackbarHost itself only occupies its snackbar bounds.
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.padding(16.dp)
        )
    }

    val current = dialogQueue.current
    if (current != null) {
        AlertDialog(
            onDismissRequest = {
                if (current.cancelable) {
                    dialogQueue.dismissCurrent()
                }
            },
            title = current.title?.let { { Text(it) } },
            text = { Text(current.message) },
            confirmButton = {
                TextButton(
                    onClick = {
                        dialogQueue.dismissCurrent()
                        current.onPositive?.invoke()
                    }
                ) {
                    Text(current.positiveText ?: defaultPositive)
                }
            },
            dismissButton = if (current.negativeText != null || current.onNegative != null) {
                {
                    TextButton(
                        onClick = {
                            dialogQueue.dismissCurrent()
                            current.onNegative?.invoke()
                        }
                    ) {
                        Text(current.negativeText ?: defaultNegative)
                    }
                }
            } else {
                null
            },
            properties = DialogProperties(
                dismissOnBackPress = current.cancelable,
                dismissOnClickOutside = current.cancelable
            )
        )
    }
}

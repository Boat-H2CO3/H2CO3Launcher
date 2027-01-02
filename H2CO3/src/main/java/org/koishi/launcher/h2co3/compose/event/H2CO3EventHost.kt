package org.koishi.launcher.h2co3.compose.event

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.DialogProperties
import org.koishi.launcher.h2co3.R

@Composable
fun H2CO3EventHost(
    bus: H2CO3EventBus = LocalH2EventBus.current,
    modifier: Modifier = Modifier
) {
    val dialogQueue = remember { H2CO3DialogQueue<H2CO3UiEffect.ShowAlert>() }
    val snackbarHostState = remember { SnackbarHostState() }
    val defaultPositive = stringResource(R.string.dialog_positive)
    val defaultNegative = stringResource(R.string.dialog_negative)

    LaunchedEffect(bus) {
        bus.effects.collect { effect ->
            when (effect) {
                is H2CO3UiEffect.ShowAlert -> dialogQueue.enqueue(effect)
                is H2CO3UiEffect.ShowSnackbar -> {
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
        modifier = modifier.fillMaxSize().imePadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.padding(16.dp).widthIn(max = 560.dp)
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
            modifier = Modifier.widthIn(min = 280.dp, max = 520.dp),
            title = current.title?.let {
                { Text(text = it, style = MaterialTheme.typography.titleLarge) }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = current.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        dialogQueue.dismissCurrent()
                        current.onPositive?.invoke()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(current.positiveText ?: defaultPositive, textAlign = TextAlign.Center, maxLines = 2)
                }
            },
            dismissButton = if (current.negativeText != null || current.onNegative != null) {
                {
                    TextButton(
                        onClick = {
                            dialogQueue.dismissCurrent()
                            current.onNegative?.invoke()
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(current.negativeText ?: defaultNegative, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
            } else {
                null
            },
            properties = DialogProperties(
                dismissOnBackPress = current.cancelable,
                dismissOnClickOutside = current.cancelable,
                usePlatformDefaultWidth = false
            )
        )
    }
}
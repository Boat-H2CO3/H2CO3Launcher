package org.koishi.launcher.h2co3.ui

import org.koishi.launcher.h2co3.compose.dialog.H2CO3DialogHandle

import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog


import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.koishi.launcher.h2co3.R as UiKitR

/**
 * Lightweight Compose alert dialog used by legacy host bridges that still need
 * a message + action buttons dialog outside an existing Compose screen.
 */
object ComposeAlertDialog {

    fun show(
        context: Context,
        message: String,
        title: String? = context.getString(UiKitR.string.dialog_alert),
        positiveText: String? = null,
        negativeText: String? = null,
        cancelable: Boolean = true,
        onPositive: (() -> Unit)? = null,
        onNegative: (() -> Unit)? = null
    ): H2CO3DialogHandle {
        val dialog = H2CO3ComposeDialog(context)
        dialog.setCancelable(cancelable)
        dialog.setPreferredMaxWidth(440f)
        dialog.setCanceledOnTouchOutside(cancelable)
        dialog.setDialogContent {
            ComposeAlertContent(
                title = title,
                message = message,
                positiveText = positiveText,
                negativeText = negativeText,
                onPositive = {
                    dialog.dismiss()
                    onPositive?.invoke()
                },
                onNegative = {
                    dialog.dismiss()
                    onNegative?.invoke()
                }
            )
        }
        dialog.show()
        return H2CO3DialogHandle { dialog.dismiss() }
    }

    /**
     * Java-friendly overload for legacy Java hosts.
     */
    @JvmStatic
    fun showRunnable(
        context: Context,
        message: String,
        title: String?,
        positiveText: String?,
        negativeText: String?,
        cancelable: Boolean,
        onPositive: Runnable?,
        onNegative: Runnable?
    ): H2CO3DialogHandle {
        return show(
            context = context,
            message = message,
            title = title,
            positiveText = positiveText,
            negativeText = negativeText,
            cancelable = cancelable,
            onPositive = onPositive?.let { { it.run() } },
            onNegative = onNegative?.let { { it.run() } }
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ComposeAlertContent(
    title: String?,
    message: String,
    positiveText: String?,
    negativeText: String?,
    onPositive: () -> Unit,
    onNegative: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(min = 280.dp, max = 440.dp)
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f, fill = false)
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState())
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (negativeText != null) {
                OutlinedButton(onClick = onNegative, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(negativeText, textAlign = TextAlign.Center)
                }
            }
            if (positiveText != null) {
                Button(onClick = onPositive, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(positiveText, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

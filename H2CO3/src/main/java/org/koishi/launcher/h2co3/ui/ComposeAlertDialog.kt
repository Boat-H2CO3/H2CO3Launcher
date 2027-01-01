package org.koishi.launcher.h2co3.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.koishi.launcher.h2co3library.R as UiKitR
import org.koishi.launcher.h2co3.compose.dialog.H2ComposeDialog
import org.koishi.launcher.h2co3.compose.dialog.H2DialogHandle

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
    ): H2DialogHandle {
        val dialog = H2ComposeDialog(context)
        dialog.setCancelable(cancelable)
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
        return H2DialogHandle { dialog.dismiss() }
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
    ): H2DialogHandle {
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
            .width(340.dp)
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
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState())
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (negativeText != null) {
                OutlinedButton(onClick = onNegative) {
                    Text(negativeText)
                }
                Spacer(Modifier.width(8.dp))
            }
            if (positiveText != null) {
                Button(onClick = onPositive) {
                    Text(positiveText)
                }
            }
        }
    }
}

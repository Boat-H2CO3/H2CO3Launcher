package org.koishi.launcher.h2co3library.component.dialog

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import java.io.IOException
import org.koishi.launcher.h2co3.compose.dialog.H2ComposeDialog
import org.koishi.launcher.h2co3.ui.R

/**
 * Pure Compose replacement for the legacy XML-backed alert dialog.
 * Preserves the legacy public API (Builder, AlertLevel, ButtonListener and
 * listener-nullable overloads) so control/style callers need no changes.
 */
class H2CO3LauncherAlertDialog(context: Context) : H2ComposeDialog(context) {

    enum class AlertLevel { ALERT, INFO }

    @FunctionalInterface
    fun interface ButtonListener {
        @Throws(IOException::class)
        fun onClick()
    }

    private var alertLevelState = mutableStateOf(AlertLevel.INFO)
    private var customTitleState = mutableStateOf<CharSequence?>(null)
    private var messageState = mutableStateOf<CharSequence?>("")
    private var positiveTextState = mutableStateOf<String?>(null)
    private var negativeTextState = mutableStateOf<String?>(null)
    private var positiveListener: ButtonListener? = null
    private var negativeListener: ButtonListener? = null

    init {
        setDialogContent {
            AlertDialogContent(
                alertLevel = alertLevelState.value,
                customTitle = customTitleState.value,
                message = messageState.value?.toString().orEmpty(),
                positiveText = positiveTextState.value,
                negativeText = negativeTextState.value,
                onPositive = {
                    try {
                        positiveListener?.onClick()
                    } catch (e: IOException) {
                        throw RuntimeException(e)
                    }
                    dismiss()
                },
                onNegative = {
                    try {
                        negativeListener?.onClick()
                    } catch (e: IOException) {
                        throw RuntimeException(e)
                    }
                    dismiss()
                }
            )
        }
    }

    fun setAlertLevel(alertLevel: AlertLevel) {
        alertLevelState.value = alertLevel
    }

    override fun setTitle(title: CharSequence?) {
        customTitleState.value = title
    }

    fun setMessage(message: CharSequence?) {
        messageState.value = message
    }

    fun setPositiveButton(text: String?, listener: ButtonListener?) {
        positiveTextState.value = text ?: context.getString(R.string.dialog_positive)
        positiveListener = listener
    }

    fun setNegativeButton(text: String?, listener: ButtonListener?) {
        negativeTextState.value = text ?: context.getString(R.string.dialog_negative)
        negativeListener = listener
    }

    class Builder(private val context: Context) {
        private val dialog = H2CO3LauncherAlertDialog(context)

        fun create(): H2CO3LauncherAlertDialog = dialog

        fun setAlertLevel(alertLevel: AlertLevel): Builder = apply { dialog.setAlertLevel(alertLevel) }

        fun setCancelable(cancelable: Boolean): Builder = apply { dialog.setCancelable(cancelable) }

        fun setTitle(title: String?): Builder = apply { dialog.setTitle(title) }

        fun setMessage(message: CharSequence?): Builder = apply { dialog.setMessage(message) }

        fun setPositiveButton(listener: ButtonListener?): Builder =
            apply { dialog.setPositiveButton(context.getString(R.string.dialog_positive), listener) }

        fun setPositiveButton(text: String?, listener: ButtonListener?): Builder =
            apply { dialog.setPositiveButton(text, listener) }

        fun setNegativeButton(listener: ButtonListener?): Builder =
            apply { dialog.setNegativeButton(context.getString(R.string.dialog_negative), listener) }

        fun setNegativeButton(text: String?, listener: ButtonListener?): Builder =
            apply { dialog.setNegativeButton(text, listener) }
    }
}

@Composable
private fun AlertDialogContent(
    alertLevel: H2CO3LauncherAlertDialog.AlertLevel,
    customTitle: CharSequence?,
    message: String,
    positiveText: String?,
    negativeText: String?,
    onPositive: () -> Unit,
    onNegative: () -> Unit
) {
    val maxContentHeight = (LocalConfiguration.current.screenHeightDp - 190).coerceIn(100, 360).dp
    Column(
        modifier = Modifier
            .widthIn(min = 280.dp, max = 420.dp)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val iconRes = if (alertLevel == H2CO3LauncherAlertDialog.AlertLevel.ALERT) {
                R.drawable.ic_baseline_warning_24
            } else {
                R.drawable.ic_baseline_info_24
            }
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MaterialTheme.colorScheme.primary)
            )
            Text(
                text = customTitle?.toString()
                    ?: (if (alertLevel == H2CO3LauncherAlertDialog.AlertLevel.ALERT) {
                        androidx.compose.ui.res.stringResource(R.string.dialog_alert)
                    } else {
                        androidx.compose.ui.res.stringResource(R.string.dialog_info)
                    }),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxContentHeight)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            if (negativeText != null) {
                OutlinedButton(onClick = onNegative, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(negativeText, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
                }
                Spacer(Modifier.width(10.dp))
            }
            if (positiveText != null) {
                Button(onClick = onPositive, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(positiveText, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
                }
            }
        }
    }
}

package org.koishi.launcher.h2co3.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun AddAuthServerDialogScreen(
    controller: AddAuthServerController,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .padding(16.dp)
            .widthIn(min = 300.dp, max = 400.dp)
    ) {
        Text(
            text = AppEnv.getString("account_add_server"),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        if (controller.step == 0) {
            OutlinedTextField(
                value = controller.url,
                onValueChange = { controller.updateUrl(it) },
                enabled = !controller.loading,
                singleLine = true,
                label = { Text(AppEnv.getString("account_add_server_url")) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Button(
                    onClick = { controller.resolve() },
                    enabled = !controller.loading
                ,
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(AppEnv.getString("button_next"))
                }
                TextButton(
                    onClick = onDismiss,
                    enabled = !controller.loading
                ,
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(AppEnv.getString("dialog_negative"))
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Text(
                    text = AppEnv.getString("account_add_server_url"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = controller.resolvedUrl,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = AppEnv.getString("account_add_server_name"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = controller.resolvedName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                TextButton(onClick = { controller.back() },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(AppEnv.getString("button_prev"))
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss,
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(AppEnv.getString("dialog_negative"))
                }
                Button(
                    onClick = {
                        controller.confirm()
                        onDismiss()
                    },
                    modifier = Modifier.heightIn(min = 48.dp).padding(start = 8.dp)
                ) {
                    Text(AppEnv.getString("dialog_positive"))
                }
            }
        }
    }
}

package org.koishi.launcher.h2co3.ui.setting


import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.game.JavaVersion
import org.koishi.launcher.h2co3.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JavaManageDialogScreen(
    controller: JavaManageController,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(min = 280.dp, max = 480.dp)
            .fillMaxWidth()
    ) {
        Text(
            text = "Java",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp, max = 360.dp),
            contentAlignment = Alignment.Center
        ) {
            if (controller.loading) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp))
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    items(controller.versions, key = { it.name }) { version ->
                        JavaVersionRow(version = version, controller = controller)
                    }
                }
            }
        }
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { controller.importJava() },
                enabled = !controller.loading,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = AppEnv.getString("import_java"),
                    textAlign = TextAlign.Center
                )
            }
            TextButton(
                onClick = { controller.selectAuto() },
                enabled = !controller.loading,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = AppEnv.getString("settings_game_java_version_auto"),
                    textAlign = TextAlign.Center
                )
            }
            TextButton(
                onClick = { controller.cancel() },
                enabled = !controller.loading,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = AppEnv.getString("button_cancel"),
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    controller.pendingRemove?.let {
        AlertDialog(
            onDismissRequest = { controller.cancelRemove() },
            modifier = Modifier.widthIn(min = 280.dp, max = 440.dp),
            properties = DialogProperties(usePlatformDefaultWidth = false),
            text = { Text(AppEnv.getString("button_remove_confirm")) },
            confirmButton = {
                TextButton(
                    onClick = { controller.confirmRemove() },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.dialog_positive), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { controller.cancelRemove() },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.dialog_negative))
                }
            }
        )
    }
}

@Composable
private fun JavaVersionRow(
    version: JavaVersion,
    controller: JavaManageController
) {
    val internal = controller.isInternal(version)
    val displayName = if (internal) {
        "${version.name} (${AppEnv.getString("internal")})"
    } else {
        version.name
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = !controller.loading) { controller.select(version) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = version.versionName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!internal) {
            TextButton(
                onClick = { controller.requestRemove(version) },
                enabled = !controller.loading,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = AppEnv.getString("button_remove"),
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

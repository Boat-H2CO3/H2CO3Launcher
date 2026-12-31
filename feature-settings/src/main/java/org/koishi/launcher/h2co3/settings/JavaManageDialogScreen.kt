package org.koishi.launcher.h2co3.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.game.JavaVersion
import org.koishi.launcher.h2co3library.R as UiKitR

@Composable
fun JavaManageDialogScreen(
    controller: JavaManageController,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(min = 340.dp, max = 480.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { controller.importJava() },
                enabled = !controller.loading,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Text(
                    text = AppEnv.getString("import_java"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = { controller.selectAuto() },
                enabled = !controller.loading,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp)
            ) {
                Text(
                    text = AppEnv.getString("settings_game_java_version_auto"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = { controller.cancel() },
                enabled = !controller.loading,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp)
            ) {
                Text(
                    text = AppEnv.getString("button_cancel"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    controller.pendingRemove?.let {
        AlertDialog(
            onDismissRequest = { controller.cancelRemove() },
            text = { Text(AppEnv.getString("button_remove_confirm")) },
            confirmButton = {
                TextButton(onClick = { controller.confirmRemove() }) {
                    Text(stringResource(UiKitR.string.dialog_positive))
                }
            },
            dismissButton = {
                TextButton(onClick = { controller.cancelRemove() }) {
                    Text(stringResource(UiKitR.string.dialog_negative))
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
            .clickable(enabled = !controller.loading) { controller.select(version) }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = version.versionName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!internal) {
            TextButton(
                onClick = { controller.requestRemove(version) },
                enabled = !controller.loading,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = AppEnv.getString("button_remove"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

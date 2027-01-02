package org.koishi.launcher.h2co3.ui.setting

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.mio.plugin.PluginManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog

class PluginManageDialog(context: Context) : H2CO3ComposeDialog(context) {
    init {
        setDialogContent {
            PluginManageScreen(onDismiss = { dismiss() })
        }
    }
}

@Composable
fun PluginManageScreen(onDismiss: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf<List<PluginManager.PluginApp>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey) {
        apps = withContext(Dispatchers.IO) { PluginManager.allApps(context) }
        loaded = true
    }

    Column(
        modifier = Modifier
            .widthIn(min = 280.dp, max = 480.dp)
            .fillMaxWidth()
    ) {
        Text(
            text = stringResource(R.string.plugin_manage_title),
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
            when {
                !loaded -> CircularProgressIndicator(modifier = Modifier.size(36.dp))
                apps.isEmpty() -> Text(
                    text = stringResource(R.string.plugin_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp)
                ) {
                    apps.forEach { app ->
                        PluginAppRow(
                            app = app,
                            onEnabledChange = { enabled ->
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        PluginManager.setEnabled(context, app.packageName, enabled)
                                        // 重建渲染器/驱动列表，使启用状态立即反映到选择对话框
                                        PluginManager.refreshAll(context)
                                    }
                                    refreshKey++
                                }
                            }
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.dialog_positive))
            }
        }
    }
}

@Composable
private fun PluginAppRow(
    app: PluginManager.PluginApp,
    onEnabledChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val enabled = PluginManager.isEnabled(context, app.packageName)
    val iconBitmap = remember(app.packageName) {
        runCatching { app.icon?.toBitmap(36, 36)?.asImageBitmap() }.getOrNull()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = null,
                modifier = Modifier.size(36.dp)
            )
        } else {
            Spacer(Modifier.size(36.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val typeLabels = app.types.map { pluginTypeLabel(it) }.distinct()
            val summary = listOfNotNull(
                app.versionName?.takeIf { it.isNotEmpty() },
                typeLabels.joinToString(" / ").takeIf { it.isNotEmpty() }
            ).joinToString(" · ")
            if (summary.isNotEmpty()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = enabled,
            onCheckedChange = { onEnabledChange(it) }
        )
    }
}

@Composable
private fun pluginTypeLabel(type: PluginManager.PluginType): String = when (type) {
    PluginManager.PluginType.RENDERER -> stringResource(R.string.plugin_type_renderer)
    PluginManager.PluginType.DRIVER -> stringResource(R.string.plugin_type_driver)
    PluginManager.PluginType.NATIVE_LIB -> stringResource(R.string.plugin_type_native)
    PluginManager.PluginType.FFMPEG -> "FFmpeg"
}

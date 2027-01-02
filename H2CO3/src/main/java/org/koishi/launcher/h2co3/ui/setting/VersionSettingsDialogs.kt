package org.koishi.launcher.h2co3.ui.setting

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.mio.data.Renderer
import com.mio.manager.LegacyRendererMapping
import com.mio.manager.RendererManager
import com.mio.plugin.DriverPlugin
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3core.util.versioning.GameVersionNumber
import org.koishi.launcher.h2co3launcher.H2CO3LauncherConfig
import org.koishi.launcher.h2co3launcher.plugins.RendererPlugin

internal data class InstallLinksDialogSpec(
    @StringRes val titleRes: Int,
    val links: List<Pair<String, String>>,
    val showCancel: Boolean
)

@Composable
internal fun VersionMessageDialog(
    message: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 280.dp, max = 480.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        text = {
            Text(
                text = message,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.dialog_positive))
            }
        }
    )
}

@Composable
internal fun MemoryValueEditDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 280.dp, max = 480.dp),
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        title = { Text(stringResource(R.string.feature_settings_edit)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (input.trim().isNotEmpty()) {
                        onConfirm(input)
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.dialog_positive))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.dialog_negative))
            }
        }
    )
}

@Composable
internal fun InstallLinksDialog(
    spec: InstallLinksDialogSpec,
    onOpenLink: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 280.dp, max = 480.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(stringResource(spec.titleRes)) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                spec.links.forEach { (label, url) ->
                    Text(
                        text = label,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                onDismiss()
                                onOpenLink(url)
                            }
                            .padding(vertical = 10.dp)
                            .wrapContentHeightSafe(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            if (spec.showCancel) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.feature_settings_button_cancel))
                }
            }
        }
    )
}

private fun Modifier.wrapContentHeightSafe(): Modifier =
    this.then(Modifier.wrapContentHeight(align = Alignment.CenterVertically))

@Composable
private fun PickerRow(
    label: String,
    selected: Boolean,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
            .wrapContentHeightSafe()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        )
        if (!subtitle.isNullOrEmpty()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun Renderer.supportsGameVersion(gameVersion: String?): Boolean {
    if (gameVersion.isNullOrEmpty()) return true
    val version = GameVersionNumber.asGameVersion(gameVersion)
    if (minMCver.isNotEmpty() && version.compareTo(minMCver) < 0) return false
    if (maxMCver.isNotEmpty() && version.compareTo(maxMCver) > 0) return false
    return true
}

private fun Renderer.versionRangeText(): String {
    val parts = mutableListOf<String>()
    if (minMCver.isNotEmpty()) parts += "≥ $minMCver"
    val displayMax = displayMaxMCver.ifEmpty { maxMCver }
    if (displayMax.isNotEmpty()) parts += "≤ $displayMax"
    return parts.joinToString(", ")
}

@Composable
internal fun RendererPickerDialog(
    selectedId: String,
    selectedLegacy: H2CO3LauncherConfig.Renderer,
    selectedCustom: String,
    gameVersion: String?,
    onSelectRenderer: (Renderer) -> Unit,
    onSelectCustom: (RendererPlugin.Renderer) -> Unit,
    onDismiss: () -> Unit
) {
    val renderers = RendererManager.rendererList.filter { it.supportsGameVersion(gameVersion) }
    val effectiveId = selectedId.ifEmpty {
        LegacyRendererMapping.idForOrdinal(selectedLegacy.ordinal).orEmpty()
    }
    // CUSTOM 旧路径仅保留新框架未识别的旧插件，避免同一插件重复出现
    val legacyPlugins = RendererPlugin.rendererList.filter { plugin ->
        renderers.none { it.des == plugin.des || it.name == plugin.des }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 280.dp, max = 480.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(stringResource(R.string.settings_h2co3Launcher_renderer)) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                renderers.forEach { renderer ->
                    val range = renderer.versionRangeText()
                    val subtitle = listOf(renderer.des, range)
                        .filter { it.isNotEmpty() }
                        .joinToString(" · ")
                    PickerRow(
                        label = renderer.name,
                        selected = renderer.id == effectiveId,
                        subtitle = subtitle.takeIf { it.isNotEmpty() }
                    ) {
                        onSelectRenderer(renderer)
                    }
                }
                legacyPlugins.forEach { plugin ->
                    PickerRow(
                        label = plugin.des,
                        selected = selectedLegacy == H2CO3LauncherConfig.Renderer.RENDERER_CUSTOM &&
                            plugin.des == selectedCustom
                    ) {
                        onSelectCustom(plugin)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.feature_settings_button_cancel))
            }
        }
    )
}

@Composable
internal fun DriverPickerDialog(
    currentDriver: String,
    onSelect: (DriverPlugin.Driver) -> Unit,
    onDismiss: () -> Unit
) {
    val drivers = DriverPlugin.driverList
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 280.dp, max = 480.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(stringResource(R.string.settings_h2co3Launcher_driver)) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                drivers.forEach { driver ->
                    PickerRow(
                        label = driver.driver,
                        selected = driver.driver == currentDriver
                    ) {
                        onSelect(driver)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.feature_settings_button_cancel))
            }
        }
    )
}

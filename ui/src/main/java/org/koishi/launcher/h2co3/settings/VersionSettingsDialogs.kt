package org.koishi.launcher.h2co3.settings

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
import org.koishi.launcher.h2co3.ui.R
import org.koishi.launcher.h2co3launcher.H2CO3LauncherConfig
import org.koishi.launcher.h2co3launcher.plugins.DriverPlugin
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
    onClick: () -> Unit
) {
    Text(
        text = label,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
            .wrapContentHeightSafe(),
        style = MaterialTheme.typography.bodyLarge,
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    )
}

@Composable
internal fun RendererPickerDialog(
    selected: H2CO3LauncherConfig.Renderer,
    selectedCustom: String,
    onSelectBuiltIn: (H2CO3LauncherConfig.Renderer) -> Unit,
    onSelectPlugin: (RendererPlugin.Renderer) -> Unit,
    onDismiss: () -> Unit
) {
    val builtIns = listOf(
        H2CO3LauncherConfig.Renderer.RENDERER_GL4ES to
            stringResource(R.string.settings_h2co3Launcher_renderer_gl4es),
        H2CO3LauncherConfig.Renderer.RENDERER_VIRGL to
            stringResource(R.string.settings_h2co3Launcher_renderer_virgl),
        H2CO3LauncherConfig.Renderer.RENDERER_VGPU to
            stringResource(R.string.settings_h2co3Launcher_renderer_vgpu),
        H2CO3LauncherConfig.Renderer.RENDERER_ZINK to
            stringResource(R.string.settings_h2co3Launcher_renderer_zink),
        H2CO3LauncherConfig.Renderer.RENDERER_FREEDRENO to
            stringResource(R.string.settings_h2co3Launcher_renderer_freedreno),
        H2CO3LauncherConfig.Renderer.RENDERER_GL4ESPLUS to
            stringResource(R.string.settings_h2co3Launcher_renderer_gl4esp),
        H2CO3LauncherConfig.Renderer.RENDERER_MOBILEGLUES to
            stringResource(R.string.settings_h2co3Launcher_renderer_mobileglues)
    )
    val plugins = RendererPlugin.rendererList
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
                builtIns.forEach { (renderer, label) ->
                    PickerRow(
                        label = label,
                        selected = selected == renderer
                    ) {
                        onSelectBuiltIn(renderer)
                    }
                }
                plugins.forEach { plugin ->
                    PickerRow(
                        label = plugin.des,
                        selected = selected == H2CO3LauncherConfig.Renderer.RENDERER_CUSTOM &&
                            plugin.des == selectedCustom
                    ) {
                        onSelectPlugin(plugin)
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

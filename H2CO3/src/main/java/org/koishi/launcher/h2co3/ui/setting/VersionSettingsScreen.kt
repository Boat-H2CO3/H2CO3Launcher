package org.koishi.launcher.h2co3.ui.setting

import org.koishi.launcher.h2co3.setting.VersionSetting


import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.mio.manager.RendererManager
import com.mio.plugin.DriverPlugin
import kotlin.math.roundToInt
import org.koishi.launcher.h2co3.compose.H2CO3Card
import org.koishi.launcher.h2co3.compose.H2CO3SettingRow
import org.koishi.launcher.h2co3.compose.H2CO3SwitchRow
import org.koishi.launcher.h2co3.compose.observeAsStateWithLifecycle
import org.koishi.launcher.h2co3.game.H2CO3LauncherGameRepository
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3core.util.platform.MemoryUtils
import org.koishi.launcher.h2co3launcher.H2CO3LauncherConfig
import org.koishi.launcher.h2co3launcher.plugins.RendererPlugin

private const val JAVA_INSTALL_GITHUB =
    "https://github.com/FCL-Team/FoldCraftLauncher/releases/tag/java"
private const val JAVA_INSTALL_NETDISK = "https://pan.quark.cn/s/d1c9894545f9"
private const val RENDERER_INSTALL_GITHUB =
    "https://github.com/Boat-H2CO3/H2CO3LauncherRendererPlugin/releases/tag/Renderer"
private const val RENDERER_INSTALL_NETDISK = "https://pan.quark.cn/s/a9f6e9d860d9"
private const val DRIVER_INSTALL_GITHUB =
    "https://github.com/Boat-H2CO3/H2CO3LauncherDriverPlugin/releases/tag/Turnip"
private const val DRIVER_INSTALL_NETDISK = "https://pan.quark.cn/s/d87c59695250"

@Composable
fun VersionSettingsScreen(
    controller: VersionSettingsController,
    modifier: Modifier = Modifier
) {
    val setting = controller.versionSetting
    if (setting == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val context = LocalContext.current
    val javaVersion by setting.javaProperty.observeAsStateWithLifecycle()
    val javaArgs by setting.javaArgsProperty.observeAsStateWithLifecycle()
    val minecraftArgs by setting.minecraftArgsProperty.observeAsStateWithLifecycle()
    val permSize by setting.permSizeProperty.observeAsStateWithLifecycle()
    val serverIp by setting.serverIpProperty.observeAsStateWithLifecycle()
    val autoMemory by setting.autoMemoryProperty.observeAsStateWithLifecycle()
    val maxMemory by setting.maxMemoryProperty.observeAsStateWithLifecycle()
    val scaleFactor by setting.scaleFactorProperty.observeAsStateWithLifecycle()
    val isolateGameDir by setting.isolateGameDirProperty.observeAsStateWithLifecycle()
    val beGesture by setting.beGestureProperty.observeAsStateWithLifecycle()
    val vkDriverSystem by setting.vkDriverSystemProperty.observeAsStateWithLifecycle()
    val bigCore by setting.bigCoreProperty.observeAsStateWithLifecycle()
    val notCheckGame by setting.notCheckGameProperty.observeAsStateWithLifecycle()
    val notCheckJvm by setting.notCheckJVMProperty.observeAsStateWithLifecycle()
    val renderer by setting.rendererProperty.observeAsStateWithLifecycle()
    val rendererId by setting.rendererIdProperty.observeAsStateWithLifecycle()
    val customRenderer by setting.customRendererProperty.observeAsStateWithLifecycle()
    val driver by setting.driverProperty.observeAsStateWithLifecycle()

    val maxMemoryMb = maxMemory.toInt()
    val scalePercent = (scaleFactor.toDouble().coerceIn(0.25, 1.0) * 100).roundToInt()
    val currentRenderer =
        renderer ?: H2CO3LauncherConfig.Renderer.RENDERER_GL4ES
    val rendererLabel = when {
        rendererId.isNotEmpty() ->
            RendererManager.findRenderer(rendererId)?.name ?: currentRenderer.toString()
        currentRenderer == H2CO3LauncherConfig.Renderer.RENDERER_CUSTOM -> customRenderer
        else -> currentRenderer.toString()
    }
    val javaLabel = if (javaVersion == "Auto") {
        stringResource(R.string.feature_settings_java_auto)
    } else {
        javaVersion
    }

    var messageDialog by remember(setting) { mutableStateOf<String?>(null) }
    var installDialog by remember(setting) { mutableStateOf<InstallLinksDialogSpec?>(null) }
    var showRendererPicker by remember(setting) { mutableStateOf(false) }
    var showDriverPicker by remember(setting) { mutableStateOf(false) }
    var showMemoryEditor by remember(setting) { mutableStateOf(false) }

    val versionIcon = controller.versionIcon
    val iconBitmap = remember(versionIcon) {
        versionIcon?.let { drawable ->
            runCatching { drawable.toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    val netdiskLabel = context.getString(R.string.feature_settings_update_netdisk)

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!controller.globalSetting) {
                H2CO3Card(contentPadding = PaddingValues(vertical = 4.dp)) {
                    H2CO3SwitchRow(
                        title = stringResource(R.string.settings_type_special_enable),
                        checked = controller.enableSpecificSettings,
                        onCheckedChange = { controller.updateEnableSpecificSettings(it) },
                        enabled = !controller.modpack
                    )
                    SettingsDivider()
                    H2CO3SettingRow(
                        title = stringResource(R.string.settings_icon),
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (iconBitmap != null) {
                                    Image(
                                        bitmap = iconBitmap,
                                        contentDescription = null,
                                        modifier = Modifier.size(30.dp)
                                    )
                                } else {
                                    Spacer(Modifier.size(30.dp))
                                }
                                Spacer(Modifier.width(4.dp))
                                SettingsIconButton(R.drawable.feature_settings_ic_edit) {
                                    controller.pickIcon()
                                }
                                SettingsIconButton(R.drawable.feature_settings_ic_close) {
                                    controller.deleteIcon()
                                }
                            }
                        }
                    )
                }
            }

            if (controller.globalSetting || controller.enableSpecificSettings) {
                H2CO3Card(contentPadding = PaddingValues(vertical = 4.dp)) {
                    H2CO3SettingRow(
                        title = stringResource(R.string.settings_game_java_version),
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ValueText(javaLabel)
                                SettingsIconButton(R.drawable.feature_settings_ic_settings) {
                                    controller.showJavaDialog { selected ->
                                        setting.javaProperty.set(selected)
                                    }
                                }
                                SettingsIconButton(R.drawable.feature_settings_ic_download) {
                                    installDialog = InstallLinksDialogSpec(
                                        titleRes = R.string.message_install_java,
                                        links = listOf(
                                            "Github" to JAVA_INSTALL_GITHUB,
                                            netdiskLabel to JAVA_INSTALL_NETDISK
                                        ),
                                        showCancel = false
                                    )
                                }
                            }
                        }
                    )
                    SettingsDivider()
                    H2CO3SwitchRow(
                        title = stringResource(R.string.settings_game_working_directory),
                        checked = isolateGameDir,
                        onCheckedChange = { setting.isolateGameDirProperty.set(it) },
                        enabled = !controller.modpack
                    )
                    SettingsDivider()
                    MemorySection(
                        setting = setting,
                        autoMemory = autoMemory,
                        maxMemoryMb = maxMemoryMb,
                        usedMemoryMb = controller.usedMemory,
                        onEditValue = { showMemoryEditor = true }
                    )
                    SettingsDivider()
                    H2CO3SettingRow(
                        title = stringResource(R.string.feature_settings_dimension),
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Slider(
                                    value = (scaleFactor.toDouble().coerceIn(0.25, 1.0) * 100)
                                        .toFloat(),
                                    onValueChange = {
                                        setting.scaleFactorProperty.set(it.roundToInt() / 100.0)
                                    },
                                    valueRange = 25f..100f,
                                    modifier = Modifier.widthIn(min = 72.dp, max = 140.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "$scalePercent %",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    )
                    SettingsDivider()
                    VersionTextFieldRow(
                        title = stringResource(R.string.settings_advanced_server_ip),
                        value = serverIp,
                        onValueChange = { setting.serverIpProperty.set(it) },
                        placeholder = stringResource(R.string.settings_advanced_server_ip_prompt)
                    )
                }

                H2CO3Card(contentPadding = PaddingValues(vertical = 4.dp)) {
                    H2CO3SettingRow(
                        title = stringResource(R.string.settings_h2co3Launcher_controller),
                        trailing = {
                            SettingsIconButton(R.drawable.feature_settings_ic_settings) {
                                controller.showControllerDialog(setting.controller) { selected ->
                                    setting.controllerProperty.set(selected)
                                }
                            }
                        }
                    )
                    SettingsDivider()
                    H2CO3SwitchRow(
                        title = stringResource(R.string.settings_h2co3Launcher_controller_injector),
                        checked = beGesture,
                        onCheckedChange = { setting.beGestureProperty.set(it) }
                    )
                    SettingsDivider()
                    H2CO3SwitchRow(
                        title = stringResource(R.string.settings_h2co3Launcher_vulkan_driver_system),
                        checked = vkDriverSystem,
                        onCheckedChange = { checked ->
                            setting.vkDriverSystemProperty.set(checked)
                            if (checked && VersionSettingsGpu.isAdrenoGpu()) {
                                messageDialog =
                                    context.getString(R.string.message_vulkan_driver_system)
                            }
                        }
                    )
                    SettingsDivider()
                    H2CO3SettingRow(
                        title = stringResource(R.string.settings_h2co3Launcher_renderer),
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ValueText(rendererLabel)
                                SettingsIconButton(R.drawable.feature_settings_ic_settings) {
                                    showRendererPicker = true
                                }
                                SettingsIconButton(R.drawable.feature_settings_ic_download) {
                                    installDialog = InstallLinksDialogSpec(
                                        titleRes = R.string.message_install_plugin,
                                        links = listOf(
                                            "Github" to RENDERER_INSTALL_GITHUB,
                                            netdiskLabel to RENDERER_INSTALL_NETDISK
                                        ),
                                        showCancel = true
                                    )
                                }
                            }
                        }
                    )
                    SettingsDivider()
                    H2CO3SettingRow(
                        title = stringResource(R.string.settings_h2co3Launcher_driver),
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ValueText(driver)
                                SettingsIconButton(R.drawable.feature_settings_ic_settings) {
                                    showDriverPicker = true
                                }
                                SettingsIconButton(R.drawable.feature_settings_ic_download) {
                                    installDialog = InstallLinksDialogSpec(
                                        titleRes = R.string.message_install_plugin,
                                        links = listOf(
                                            "Github" to DRIVER_INSTALL_GITHUB,
                                            netdiskLabel to DRIVER_INSTALL_NETDISK
                                        ),
                                        showCancel = true
                                    )
                                }
                            }
                        }
                    )
                    SettingsDivider()
                    H2CO3SwitchRow(
                        title = stringResource(R.string.settings_h2co3Launcher_bigcore),
                        checked = bigCore,
                        onCheckedChange = { setting.bigCoreProperty.set(it) }
                    )
                }

                H2CO3Card(contentPadding = PaddingValues(vertical = 4.dp)) {
                    H2CO3SwitchRow(
                        title = stringResource(R.string.settings_advanced_dont_check_game_completeness),
                        checked = notCheckGame,
                        onCheckedChange = { setting.notCheckGameProperty.set(it) }
                    )
                    SettingsDivider()
                    H2CO3SwitchRow(
                        title = stringResource(R.string.settings_advanced_dont_check_jvm_validity),
                        checked = notCheckJvm,
                        onCheckedChange = { setting.notCheckJVMProperty.set(it) }
                    )
                    SettingsDivider()
                    VersionTextFieldRow(
                        title = stringResource(R.string.feature_settings_minecraft_args),
                        value = minecraftArgs,
                        onValueChange = { setting.minecraftArgsProperty.set(it) },
                        placeholder = stringResource(
                            R.string.settings_advanced_minecraft_arguments_prompt
                        )
                    )
                    SettingsDivider()
                    VersionTextFieldRow(
                        title = stringResource(R.string.feature_settings_java_args),
                        value = javaArgs,
                        onValueChange = { setting.javaArgsProperty.set(it) }
                    )
                    SettingsDivider()
                    VersionTextFieldRow(
                        title = stringResource(
                            R.string.settings_advanced_java_permanent_generation_space
                        ),
                        value = permSize,
                        onValueChange = { setting.permSizeProperty.set(it) },
                        placeholder = stringResource(
                            R.string.settings_advanced_java_permanent_generation_space_prompt
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
        }

        messageDialog?.let { message ->
            VersionMessageDialog(message = message, onDismiss = { messageDialog = null })
        }
        installDialog?.let { spec ->
            InstallLinksDialog(
                spec = spec,
                onOpenLink = { url -> SettingsActions.openLink(context, url) },
                onDismiss = { installDialog = null }
            )
        }
        if (showRendererPicker) {
            RendererPickerDialog(
                selectedId = rendererId,
                selectedLegacy = currentRenderer,
                selectedCustom = customRenderer,
                gameVersion = controller.gameVersion,
                onSelectRenderer = { renderer ->
                    setting.rendererIdProperty.set(renderer.id)
                    showRendererPicker = false
                },
                onSelectCustom = { plugin ->
                    setting.rendererIdProperty.set("")
                    setting.rendererProperty.set(H2CO3LauncherConfig.Renderer.RENDERER_CUSTOM)
                    RendererPlugin.selected = plugin
                    setting.customRendererProperty.set(plugin.des)
                    showRendererPicker = false
                },
                onDismiss = { showRendererPicker = false }
            )
        }
        if (showDriverPicker) {
            DriverPickerDialog(
                currentDriver = driver,
                onSelect = { selectedDriver ->
                    setting.driverProperty.set(selectedDriver.driver)
                    DriverPlugin.selected = selectedDriver
                    showDriverPicker = false
                },
                onDismiss = { showDriverPicker = false }
            )
        }
        if (showMemoryEditor) {
            MemoryValueEditDialog(
                onConfirm = { raw ->
                    if (Regex("\\d+(\\.\\d+)?$").matches(raw)) {
                        raw.toDoubleOrNull()?.toInt()?.let {
                            setting.maxMemoryProperty.set(it)
                        }
                    }
                    showMemoryEditor = false
                },
                onDismiss = { showMemoryEditor = false }
            )
        }
    }
}

@Composable
private fun MemorySection(
    setting: VersionSetting,
    autoMemory: Boolean,
    maxMemoryMb: Int,
    usedMemoryMb: Int,
    onEditValue: () -> Unit
) {
    val context = LocalContext.current
    val totalMemoryMb = MemoryUtils.getTotalDeviceMemory(context)
    val freeMemoryMb = MemoryUtils.getFreeDeviceMemory(context)
    val sliderMax = totalMemoryMb.coerceAtLeast(1)
    val sliderValue = maxMemoryMb.coerceIn(0, sliderMax).toFloat()
    val allocatedMb = (H2CO3LauncherGameRepository.getAllocatedMemory(
        maxMemoryMb.toLong() * 1024L * 1024L,
        freeMemoryMb.toLong() * 1024L * 1024L,
        autoMemory
    ) / 1024.0 / 1024.0).toInt()
    val secondProgress = usedMemoryMb + if (autoMemory) allocatedMb else maxMemoryMb

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = stringResource(R.string.feature_settings_memory),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        H2CO3SwitchRow(
            title = stringResource(R.string.settings_memory_auto_allocate),
            checked = autoMemory,
            onCheckedChange = { setting.autoMemoryProperty.set(it) }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(
                    if (autoMemory) {
                        R.string.feature_settings_memory_lower_bound
                    } else {
                        R.string.feature_settings_memory
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(8.dp))
            Slider(
                value = sliderValue,
                onValueChange = {
                    setting.maxMemoryProperty.set(it.roundToInt().coerceIn(0, sliderMax))
                },
                valueRange = 0f..sliderMax.toFloat(),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onEditValue)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$maxMemoryMb MB",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        MemoryBar(
            firstProgress = usedMemoryMb,
            secondProgress = secondProgress,
            max = totalMemoryMb,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )
        Text(
            text = stringResource(
                R.string.settings_memory_used_per_total,
                usedMemoryMb / 1024.0,
                totalMemoryMb / 1024.0
            ),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val maxMemoryBytes = maxMemoryMb.toLong() * 1024L * 1024L
        val exceeded = maxMemoryBytes / 1024.0 / 1024.0 > freeMemoryMb
        val allocateRes = when {
            exceeded && autoMemory -> R.string.settings_memory_allocate_auto_exceeded
            exceeded -> R.string.settings_memory_allocate_manual_exceeded
            autoMemory -> R.string.settings_memory_allocate_auto
            else -> R.string.settings_memory_allocate_manual
        }
        val allocatedBytes = H2CO3LauncherGameRepository.getAllocatedMemory(
            maxMemoryBytes,
            freeMemoryMb.toLong() * 1024L * 1024L,
            autoMemory
        )
        Text(
            text = stringResource(
                allocateRes,
                maxMemoryBytes / 1024.0 / 1024.0 / 1024.0,
                allocatedBytes / 1024.0 / 1024.0 / 1024.0,
                freeMemoryMb / 1024.0
            ),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            color = if (exceeded) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun MemoryBar(
    firstProgress: Int,
    secondProgress: Int,
    max: Int,
    modifier: Modifier = Modifier
) {
    val firstFraction = if (max > 0) (firstProgress.toFloat() / max).coerceIn(0f, 1f) else 0f
    val secondFraction = if (max > 0) (secondProgress.toFloat() / max).coerceIn(0f, 1f) else 0f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (secondFraction > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(secondFraction)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            )
        }
        if (firstFraction > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(firstFraction)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

@Composable
private fun VersionTextFieldRow(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth < 420.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = placeholder?.let { hint -> { Text(hint) } },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    keyboardOptions = keyboardOptions
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(0.45f),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3
                )
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.weight(0.55f),
                    singleLine = true,
                    placeholder = placeholder?.let { hint -> { Text(hint) } },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    keyboardOptions = keyboardOptions
                )
            }
        }
    }
}

@Composable
private fun ValueText(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .widthIn(max = 180.dp)
            .padding(end = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 3
    )
}

@Composable
private fun SettingsIconButton(
    @DrawableRes iconRes: Int,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

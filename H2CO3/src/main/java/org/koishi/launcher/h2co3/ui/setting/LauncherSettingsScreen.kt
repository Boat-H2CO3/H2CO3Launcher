package org.koishi.launcher.h2co3.ui.setting

import org.koishi.launcher.h2co3.setting.ConfigHolder


import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koishi.launcher.h2co3.compose.H2CO3Card
import org.koishi.launcher.h2co3.compose.H2CO3DropdownRow
import org.koishi.launcher.h2co3.compose.H2CO3LocaleState
import org.koishi.launcher.h2co3.compose.H2CO3SettingRow
import org.koishi.launcher.h2co3.compose.H2CO3SwitchRow
import org.koishi.launcher.h2co3.compose.observeAsStateWithLifecycle
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.upgrade.UpdateChecker
import org.koishi.launcher.h2co3core.task.FetchTask
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.LocaleUtils

private data class LanguageOption(val index: Int, val label: String)

private data class ProviderOption(val id: String, val label: String)

private data class MessageDialog(val message: String)

private const val MIN_DOWNLOAD_THREADS = 1
private const val MAX_DOWNLOAD_THREADS = 128

@Composable
fun LauncherSettingsScreen(
    activity: Activity,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config = remember { ConfigHolder.config() }

    var languageIndex by remember { mutableIntStateOf(LocaleUtils.getLanguage(context)) }
    val autoSource by config.autoChooseDownloadTypeProperty().observeAsStateWithLifecycle()
    val versionListSource by config.versionListSourceProperty().observeAsStateWithLifecycle()
    val downloadType by config.downloadTypeProperty().observeAsStateWithLifecycle()
    val autoThreads by config.autoDownloadThreadsProperty().observeAsStateWithLifecycle()
    val threads by config.downloadThreadsProperty().observeAsStateWithLifecycle()
    var updateChecking by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<MessageDialog?>(null) }
    val pluginManageDialog = remember { PluginManageDialog(context) }
    val vulkanCheckDialog = remember { VulkanCheckDialog(context) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            SettingsActions.ensurePeriodicCacheClean(context)
        }
    }

    fun launchUpdateCheck() {
        if (updateChecking || UpdateChecker.getInstance().isChecking) return
        updateChecking = true
        UpdateChecker.getInstance().checkManually(context)
            .whenComplete(Schedulers.androidUIThread(), Task.FinalizedCallback { e ->
                updateChecking = false
                if (e != null) {
                    dialog = MessageDialog(
                        context.getString(R.string.feature_settings_update_check_failed) + "\n" + e
                    )
                }
            })
            .start()
    }

    fun launchLogExport() {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                SettingsActions.exportLogs(context)
            }
            dialog = MessageDialog(result.message)
        }
    }

    val languageOptions = listOf(
        LanguageOption(0, stringResource(R.string.settings_launcher_language_system)),
        LanguageOption(1, stringResource(R.string.feature_settings_language_english)),
        LanguageOption(2, stringResource(R.string.feature_settings_language_simplified_chinese)),
        LanguageOption(3, stringResource(R.string.feature_settings_language_russian)),
        LanguageOption(4, stringResource(R.string.feature_settings_language_brazilian_portuguese)),
        LanguageOption(5, stringResource(R.string.feature_settings_language_persian))
    )
    val versionListOptions = listOf(
        ProviderOption("official", stringResource(R.string.download_provider_official)),
        ProviderOption("balanced", stringResource(R.string.download_provider_balanced)),
        ProviderOption("mirror", stringResource(R.string.download_provider_mirror))
    )
    val downloadTypeOptions = listOf(
        ProviderOption("mojang", stringResource(R.string.download_provider_mojang)),
        ProviderOption("bmclapi", stringResource(R.string.download_provider_bmclapi))
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingsCard {
            H2CO3DropdownRow(
                title = stringResource(R.string.feature_settings_language),
                options = languageOptions,
                selected = languageOptions.firstOrNull { it.index == languageIndex } ?: languageOptions[0],
                onSelected = { option ->
                    languageIndex = option.index
                    H2CO3LocaleState.applyLanguage(context, option.index)
                },
                label = { it.label }
            )
            H2CO3SettingRow(
                title = stringResource(R.string.settings_launcher_upgrade),
                trailing = {
                    SettingsActionButton(
                        text = stringResource(R.string.settings_launcher_upgrade_check),
                        onClick = { launchUpdateCheck() }
                    )
                }
            )
            H2CO3SettingRow(
                title = stringResource(R.string.settings_launcher_cache),
                trailing = {
                    SettingsActionButton(
                        text = stringResource(R.string.settings_launcher_clear_cache),
                        onClick = { SettingsActions.clearCache() }
                    )
                }
            )
            H2CO3SettingRow(
                title = stringResource(R.string.settings_launcher_debug),
                trailing = {
                    SettingsActionButton(
                        text = stringResource(R.string.settings_launcher_launcher_log_export),
                        onClick = { launchLogExport() }
                    )
                }
            )
        }

        SettingsCard {
            H2CO3SettingRow(
                title = stringResource(R.string.settings_launcher_cursor),
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsActionButton(
                            text = stringResource(R.string.button_reset),
                            onClick = { SettingsActions.resetCursor() }
                        )
                        SettingsActionButton(
                            text = stringResource(R.string.button_set),
                            onClick = { SettingsActions.pickCursor(activity) }
                        )
                    }
                }
            )
            H2CO3SettingRow(
                title = stringResource(R.string.settings_launcher_menu_icon),
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsActionButton(
                            text = stringResource(R.string.button_reset),
                            onClick = { SettingsActions.resetMenuIcon() }
                        )
                        SettingsActionButton(
                            text = stringResource(R.string.button_set),
                            onClick = { SettingsActions.pickMenuIcon(activity) }
                        )
                    }
                }
            )
        }

        SettingsCard {
            SettingsGroupHeader(text = stringResource(R.string.feature_settings_download_source))
            H2CO3SwitchRow(
                title = stringResource(R.string.settings_launcher_download_source_auto),
                checked = autoSource,
                onCheckedChange = { checked ->
                    config.autoChooseDownloadTypeProperty().set(checked)
                }
            )
            if (autoSource) {
                H2CO3DropdownRow(
                    title = stringResource(R.string.feature_settings_download_source),
                    options = versionListOptions,
                    selected = versionListOptions.firstOrNull { it.id == versionListSource }
                        ?: versionListOptions[1],
                    onSelected = { option ->
                        config.versionListSourceProperty().set(option.id)
                    },
                    label = { it.label }
                )
            } else {
                H2CO3DropdownRow(
                    title = stringResource(R.string.feature_settings_download_source),
                    options = downloadTypeOptions,
                    selected = downloadTypeOptions.firstOrNull { it.id == downloadType }
                        ?: downloadTypeOptions[1],
                    onSelected = { option ->
                        config.downloadTypeProperty().set(option.id)
                    },
                    label = { it.label }
                )
            }
        }

        SettingsCard {
            SettingsGroupHeader(text = stringResource(R.string.settings_launcher_download))
            H2CO3SwitchRow(
                title = stringResource(R.string.settings_launcher_download_threads_auto),
                checked = autoThreads,
                onCheckedChange = { checked ->
                    config.autoDownloadThreadsProperty().set(checked)
                    if (checked) {
                        config.downloadThreadsProperty().set(FetchTask.DEFAULT_CONCURRENCY)
                    }
                }
            )
            val threadProgress = threads.toInt()
                .coerceIn(MIN_DOWNLOAD_THREADS, MAX_DOWNLOAD_THREADS)
            H2CO3SettingRow(
                title = stringResource(R.string.settings_launcher_download_threads),
                trailing = { Text(text = threadProgress.toString()) }
            )
            Slider(
                value = threadProgress.toFloat(),
                onValueChange = { value ->
                    config.downloadThreadsProperty().set(
                        value.roundToInt().coerceIn(MIN_DOWNLOAD_THREADS, MAX_DOWNLOAD_THREADS)
                    )
                },
                valueRange = MIN_DOWNLOAD_THREADS.toFloat()..MAX_DOWNLOAD_THREADS.toFloat(),
                steps = MAX_DOWNLOAD_THREADS - MIN_DOWNLOAD_THREADS - 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
        }
        SettingsCard {
            H2CO3SettingRow(
                title = stringResource(R.string.plugin_manage_title),
                trailing = {
                    SettingsActionButton(
                        text = stringResource(R.string.plugin_manage_open),
                        onClick = { pluginManageDialog.show() }
                    )
                }
            )
            H2CO3SettingRow(
                title = stringResource(R.string.vulkan_check_title),
                trailing = {
                    SettingsActionButton(
                        text = stringResource(R.string.vulkan_check_start),
                        onClick = { vulkanCheckDialog.show() }
                    )
                }
            )
        }
    }

    dialog?.let { currentDialog ->
        AlertDialog(
            onDismissRequest = {},
            modifier = Modifier.widthIn(min = 280.dp, max = 480.dp),
            confirmButton = {
                TextButton(
                    onClick = { dialog = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = stringResource(R.string.dialog_positive), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            },
            text = {
                Text(
                    text = currentDialog.message,
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                )
            },
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false
            )
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    H2CO3Card(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 4.dp),
        content = content
    )
}

@Composable
private fun SettingsGroupHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun SettingsActionButton(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Text(text = text, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
    }
}

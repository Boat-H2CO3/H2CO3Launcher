package org.koishi.launcher.h2co3.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.koishi.launcher.h2co3.ui.R
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun ModpackInfoScreen(
    controller: ModpackInfoController,
    modifier: Modifier = Modifier
) {
    val options = controller.options
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = AppEnv.getString("modpack_wizard_step_initialization_warning"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = AppEnv.getString("modpack_wizard_step_initialization_exported_version"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = controller.versionName,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FormField(
                        label = AppEnv.getString("modpack_name"),
                        value = controller.name,
                        onValueChange = { controller.name = it }
                    )
                    FormField(
                        label = AppEnv.getString("archive_author"),
                        value = controller.author,
                        onValueChange = { controller.author = it }
                    )
                    FormField(
                        label = AppEnv.getString("archive_version"),
                        value = controller.version,
                        onValueChange = { controller.version = it }
                    )
                    if (options.requireFileApi) {
                        FormField(
                            label = AppEnv.getString("modpack_file_api"),
                            value = controller.fileApi,
                            onValueChange = { controller.fileApi = it },
                            placeholder = controller.fileApiHint
                        )
                    }
                    if (options.requireLaunchArguments) {
                        FormField(
                            label = AppEnv.getString("settings_advanced_minecraft_arguments"),
                            value = controller.launchArguments,
                            onValueChange = { controller.launchArguments = it }
                        )
                    }
                    if (options.requireJavaArguments) {
                        FormField(
                            label = AppEnv.getString("settings_advanced_jvm_args"),
                            value = controller.javaArguments,
                            onValueChange = { controller.javaArguments = it }
                        )
                    }
                    if (options.requireUrl) {
                        FormField(
                            label = AppEnv.getString("modpack_origin_url"),
                            value = controller.url,
                            onValueChange = { controller.url = it }
                        )
                    }
                    if (options.requireOrigins) {
                        FormField(
                            label = AppEnv.getString("modpack_origin_mcbbs"),
                            value = controller.mcbbsThreadId,
                            onValueChange = { controller.mcbbsThreadId = it }
                        )
                    }
                    if (options.requireMinMemory) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = AppEnv.getString("settings_memory"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = AppEnv.getString("settings_memory_lower_bound"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${controller.minMemory} MB",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Slider(
                            value = controller.minMemory.toFloat(),
                            onValueChange = { controller.minMemory = it.toInt() },
                            valueRange = 0f..16384f
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FormField(
                        label = AppEnv.getString("modpack_desc"),
                        value = controller.description,
                        onValueChange = { controller.description = it },
                        singleLine = false
                    )
                    if (options.requireAuthlibInjectorServer) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ServerDropdown(controller)
                    }
                    if (options.requireForceUpdate) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = AppEnv.getString("modpack_wizard_step_initialization_force_update"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(10.dp))
                            Switch(
                                checked = controller.forceUpdate,
                                onCheckedChange = { controller.forceUpdate = it }
                            )
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable { controller.choosePath() },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = AppEnv.getString("modpack_wizard_step_initialization_save"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = controller.path,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            painter = painterResource(R.drawable.feature_manage_ic_edit),
                            contentDescription = AppEnv.getString("modpack_wizard_step_initialization_save"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = AppEnv.getString("archive_name"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(
                            value = controller.fileName,
                            onValueChange = { controller.fileName = it },
                            placeholder = { Text(AppEnv.getString("input_hint_not_empty")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = ".zip",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Button(
                onClick = { controller.submit() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(AppEnv.getString("button_next"), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    singleLine: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 2) },
        placeholder = if (placeholder.isNotEmpty()) {
            { Text(placeholder) }
        } else {
            null
        },
        singleLine = singleLine,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ServerDropdown(controller: ModpackInfoController) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { expanded = true }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = AppEnv.getString("account_injector_server"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = controller.authlibInjectorServerName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                painter = painterResource(R.drawable.feature_manage_ic_arrow_forward),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            controller.authlibServerNames.forEach { name ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        expanded = false
                        controller.authlibInjectorServerName = name
                    }
                )
            }
        }
    }
}

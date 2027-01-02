package org.koishi.launcher.h2co3.ui.controller

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.util.AppEnv

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControllerUploadDialogScreen(
    controller: ControllerUploadDialogController,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var languageExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .widthIn(min = 280.dp, max = 460.dp)
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Text(
            text = AppEnv.getString("control_info_edit"),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(top = 10.dp)
        ) {
            OutlinedTextField(
                value = controller.name,
                onValueChange = { controller.name = it },
                singleLine = true,
                label = { Text(AppEnv.getString("control_info_name")) },
                placeholder = { Text(AppEnv.getString("input_hint_not_empty")) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = controller.author,
                onValueChange = { controller.author = it },
                singleLine = true,
                label = { Text(AppEnv.getString("control_info_author")) },
                placeholder = { Text(AppEnv.getString("input_hint_not_empty")) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = controller.intro,
                onValueChange = { controller.intro = it },
                singleLine = true,
                label = { Text(AppEnv.getString("control_info_intro")) },
                placeholder = { Text(AppEnv.getString("input_hint_not_empty")) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = controller.description,
                onValueChange = { controller.description = it },
                singleLine = true,
                label = { Text(AppEnv.getString("control_info_description")) },
                placeholder = { Text(AppEnv.getString("input_hint_not_empty")) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text(AppEnv.getString("control_info_lang"))
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { languageExpanded = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = controller.languages[controller.selectedLanguageIndex].label,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.weight(1f)
                    )
                    Text("▾")
                }
                DropdownMenu(
                    expanded = languageExpanded,
                    onDismissRequest = { languageExpanded = false }
                ) {
                    controller.languages.forEachIndexed { index, option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = {
                                controller.selectedLanguageIndex = index
                                languageExpanded = false
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(AppEnv.getString("control_info_device"))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DeviceCheckItem(
                    label = AppEnv.getString("control_download_device_phone"),
                    checked = controller.phone,
                    onCheckedChange = { controller.phone = it },
                    modifier = Modifier.weight(1f)
                )
                DeviceCheckItem(
                    label = AppEnv.getString("control_download_device_pad"),
                    checked = controller.pad,
                    onCheckedChange = { controller.pad = it },
                    modifier = Modifier.weight(1f)
                )
                DeviceCheckItem(
                    label = AppEnv.getString("control_download_device_other"),
                    checked = controller.other,
                    onCheckedChange = { controller.other = it },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = AppEnv.getString("control_info_icon"),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = controller.iconPath,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(2f)
                        .padding(horizontal = 6.dp)
                )
                IconButton(onClick = { controller.pickIcon() }) {
                    Icon(
                        painter = painterResource(R.drawable.feature_controller_ic_edit),
                        contentDescription = null
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = AppEnv.getString("control_info_screenshot"),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { controller.pickScreenshots() }) {
                    Icon(
                        painter = painterResource(R.drawable.feature_controller_ic_add),
                        contentDescription = null
                    )
                }
            }
            controller.screenshots.forEach { path ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = path,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    IconButton(onClick = { controller.removeScreenshot(path) }) {
                        Icon(
                            painter = painterResource(R.drawable.feature_controller_ic_close),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { controller.submit() },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = AppEnv.getString("action_share"),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
            }
            TextButton(
                onClick = onCancel,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = AppEnv.getString("dialog_negative"),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun DeviceCheckItem(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(end = 2.dp)
        )
    }
}

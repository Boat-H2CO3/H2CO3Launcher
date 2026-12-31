package org.koishi.launcher.h2co3.controller

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.feature.controller.R
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun ControllerUploadDialogScreen(
    controller: ControllerUploadDialogController,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var languageExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .widthIn(min = 300.dp, max = 420.dp)
            .verticalScroll(rememberScrollState())
            .padding(10.dp)
    ) {
        Text(
            text = AppEnv.getString("control_info_edit"),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = controller.name,
            onValueChange = { controller.name = it },
            singleLine = true,
            label = { Text(AppEnv.getString("control_info_name")) },
            placeholder = { Text(AppEnv.getString("input_hint_not_empty")) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(5.dp))
        OutlinedTextField(
            value = controller.author,
            onValueChange = { controller.author = it },
            singleLine = true,
            label = { Text(AppEnv.getString("control_info_author")) },
            placeholder = { Text(AppEnv.getString("input_hint_not_empty")) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(5.dp))
        OutlinedTextField(
            value = controller.intro,
            onValueChange = { controller.intro = it },
            singleLine = true,
            label = { Text(AppEnv.getString("control_info_intro")) },
            placeholder = { Text(AppEnv.getString("input_hint_not_empty")) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(5.dp))
        OutlinedTextField(
            value = controller.description,
            onValueChange = { controller.description = it },
            singleLine = true,
            label = { Text(AppEnv.getString("control_info_description")) },
            placeholder = { Text(AppEnv.getString("input_hint_not_empty")) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(5.dp))
        Text(AppEnv.getString("control_info_lang"))
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { languageExpanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = controller.languages[controller.selectedLanguageIndex].label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(AppEnv.getString("control_info_device"))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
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
        Spacer(Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = AppEnv.getString("control_info_icon"),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = controller.iconPath,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { controller.pickIcon() }) {
                Icon(
                    painter = painterResource(R.drawable.feature_controller_ic_edit),
                    contentDescription = null
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = path,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { controller.removeScreenshot(path) }) {
                    Icon(
                        painter = painterResource(R.drawable.feature_controller_ic_close),
                        contentDescription = null
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = { controller.submit() }) {
                Text(
                    text = AppEnv.getString("action_share"),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            TextButton(onClick = onCancel) {
                Text(
                    text = AppEnv.getString("dialog_negative"),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary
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
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(
            text = label,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

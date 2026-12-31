package org.koishi.launcher.h2co3.controller

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun ControllerInfoDialogScreen(
    controller: ControllerInfoDialogController,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(min = 300.dp, max = 400.dp)
            .verticalScroll(rememberScrollState())
            .padding(10.dp)
    ) {
        Text(
            text = controller.title,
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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Checkbox(
                checked = controller.moreInfo,
                onCheckedChange = { controller.moreInfo = it }
            )
            Text(AppEnv.getString("control_info_more"))
        }
        if (controller.moreInfo) {
            OutlinedTextField(
                value = controller.version,
                onValueChange = { controller.version = it },
                singleLine = true,
                label = { Text(AppEnv.getString("control_info_version")) },
                placeholder = { Text(AppEnv.getString("input_hint_optional")) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(5.dp))
            OutlinedTextField(
                value = controller.versionCode,
                onValueChange = { value ->
                    if (value.all { it.isDigit() }) {
                        controller.versionCode = value
                    }
                },
                singleLine = true,
                label = { Text(AppEnv.getString("control_info_version_code")) },
                placeholder = { Text(AppEnv.getString("input_hint_not_empty")) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(5.dp))
            OutlinedTextField(
                value = controller.author,
                onValueChange = { controller.author = it },
                singleLine = true,
                label = { Text(AppEnv.getString("control_info_author")) },
                placeholder = { Text(AppEnv.getString("input_hint_optional")) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(5.dp))
            OutlinedTextField(
                value = controller.description,
                onValueChange = { controller.description = it },
                singleLine = true,
                label = { Text(AppEnv.getString("control_info_description")) },
                placeholder = { Text(AppEnv.getString("input_hint_optional")) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = { controller.submit() }) {
                Text(
                    text = AppEnv.getString("dialog_positive"),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            TextButton(onClick = { controller.cancel() }) {
                Text(
                    text = AppEnv.getString("dialog_negative"),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

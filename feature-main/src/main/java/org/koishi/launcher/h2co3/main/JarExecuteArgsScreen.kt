package org.koishi.launcher.h2co3.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.koishi.launcher.h2co3.feature.main.R

/**
 * Compose replacement for the legacy custom Jar arguments input dialog.
 */
@Composable
fun JarExecuteArgsScreen(
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var args by remember { mutableStateOf("") }
    Column(
        modifier = modifier
            .width(360.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.jar_execute_custom_args),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = args,
            onValueChange = { args = it },
            placeholder = { Text("-jar xxx") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { onConfirm(args) }) {
                Text(stringResource(R.string.feature_main_dialog_positive))
            }
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = onCancel) {
                Text(stringResource(R.string.feature_main_dialog_negative))
            }
        }
    }
}

package org.koishi.launcher.h2co3.download

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun ModpackInstallScreen(controller: ModpackInstallController) {
    LaunchedEffect(controller) {
        controller.load()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 10.dp, top = 10.dp, end = 10.dp)
    ) {
        when {
            controller.loading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center)
            )

            !controller.loaded -> Box(modifier = Modifier.fillMaxSize())

            else -> Column(modifier = Modifier.fillMaxSize()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        FormRow(label = AppEnv.getString("archive_name")) {
                            OutlinedTextField(
                                value = controller.nameInput,
                                onValueChange = controller::updateName,
                                enabled = controller.nameEnabled,
                                singleLine = true,
                                modifier = Modifier.width(220.dp)
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        FormRow(label = AppEnv.getString("modpack_name")) {
                            Text(text = controller.modpackName, maxLines = 1)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        FormRow(label = AppEnv.getString("archive_version")) {
                            Text(text = controller.modpackVersion, maxLines = 1)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        FormRow(label = AppEnv.getString("archive_author")) {
                            Text(text = controller.modpackAuthor, maxLines = 1)
                        }
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (controller.describeVisible) {
                    Button(
                        onClick = controller::onDescribe,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = AppEnv.getString("modpack_description"))
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
                Button(
                    onClick = controller::onInstallClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = AppEnv.getString("button_install"))
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun FormRow(
    label: String,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label)
        Spacer(modifier = Modifier.weight(1f))
        content()
    }
}

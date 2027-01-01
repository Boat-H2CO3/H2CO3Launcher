package org.koishi.launcher.h2co3.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.ui.R
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun CreateAccountDialogScreen(
    controller: CreateAccountController,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .padding(16.dp)
            .widthIn(min = 280.dp, max = 400.dp)
            .fillMaxWidth()
    ) {
        Text(
            text = controller.title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        if (controller.showMethodSwitcher) {
            Spacer(Modifier.height(10.dp))
            TabRow(
                selectedTabIndex = controller.selectedTab,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = controller.selectedTab == 0,
                    onClick = { controller.selectTab(0) },
                    enabled = !controller.loading,
                    text = { Text(AppEnv.getString("account_methods_offline"), style = MaterialTheme.typography.labelLarge, maxLines = 2, textAlign = TextAlign.Center) }
                )
                Tab(
                    selected = controller.selectedTab == 1,
                    onClick = { controller.selectTab(1) },
                    enabled = !controller.loading,
                    text = { Text(AppEnv.getString("account_methods_microsoft"), style = MaterialTheme.typography.labelLarge, maxLines = 2, textAlign = TextAlign.Center) }
                )
                Tab(
                    selected = controller.selectedTab == 2,
                    onClick = { controller.selectTab(2) },
                    enabled = !controller.loading,
                    text = { Text(AppEnv.getString("account_methods_authlib_injector"), style = MaterialTheme.typography.labelLarge, maxLines = 2, textAlign = TextAlign.Center) }
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 10.dp)
        ) {
            when (controller.method) {
                AccountMethod.OFFLINE -> {
                    OutlinedTextField(
                        value = controller.username,
                        onValueChange = { controller.updateUsername(it) },
                        enabled = !controller.loading,
                        singleLine = true,
                        label = { Text(AppEnv.getString("account_create_username")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                AccountMethod.MICROSOFT -> {
                    Text(
                        text = AppEnv.getString("account_methods_microsoft_hint"),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                AccountMethod.EXTERNAL -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = AppEnv.getString("account_create_server"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = controller.serverName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (controller.homeLink != null) {
                            IconButton(onClick = { controller.openHome() }) {
                                Icon(
                                    painter = painterResource(R.drawable.feature_account_ic_home),
                                    contentDescription = AppEnv.getString("account_create_home"),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        if (controller.registerLink != null) {
                            IconButton(onClick = { controller.openRegister() }) {
                                Icon(
                                    painter = painterResource(R.drawable.feature_account_ic_person_add),
                                    contentDescription = AppEnv.getString("account_create_register"),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = controller.username,
                        onValueChange = { controller.updateUsername(it) },
                        enabled = !controller.loading,
                        singleLine = true,
                        label = { Text(AppEnv.getString("account_create_username")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = controller.password,
                        onValueChange = { controller.updatePassword(it) },
                        enabled = !controller.loading,
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text(AppEnv.getString("account_create_password")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { controller.login() },
                enabled = !controller.loading,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(AppEnv.getString("account_login"), textAlign = TextAlign.Center)
            }
            TextButton(
                onClick = { controller.cancel() },
                enabled = !controller.loading,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(AppEnv.getString("dialog_negative"), textAlign = TextAlign.Center)
            }
        }
    }
}

package org.koishi.launcher.h2co3.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.compose.observeAsStateWithLifecycle
import org.koishi.launcher.h2co3.game.TexturesLoader
import org.koishi.launcher.h2co3.setting.Accounts
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.auth.Account
import org.koishi.launcher.h2co3core.auth.authlibinjector.AuthlibInjectorAccount
import org.koishi.launcher.h2co3core.auth.authlibinjector.AuthlibInjectorServer
import org.koishi.launcher.h2co3core.auth.microsoft.MicrosoftAccount
import org.koishi.launcher.h2co3core.auth.offline.OfflineAccount
import org.koishi.launcher.h2co3core.auth.yggdrasil.TextureType
import org.koishi.launcher.h2co3core.auth.yggdrasil.YggdrasilAccount
import org.koishi.launcher.h2co3core.fakefx.beans.binding.Bindings.createBooleanBinding
import org.koishi.launcher.h2co3core.util.fakefx.BindingMapping
import java.util.concurrent.Callable

@Composable
fun AccountDialogScreen(
    controller: AccountDialogController,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(min = 280.dp, max = 680.dp)
            .fillMaxWidth()
            .heightIn(min = 320.dp, max = 560.dp)
            .padding(16.dp)
    ) {
        Text(
            text = AppEnv.getString("account"),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
            if (maxWidth >= 560.dp) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AccountListPane(controller = controller, modifier = Modifier.weight(0.45f).fillMaxHeight())
                    AccountSidePane(controller = controller, modifier = Modifier.weight(0.55f).fillMaxHeight())
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AccountListPane(controller = controller, modifier = Modifier.weight(1f).fillMaxWidth())
                    AccountSidePane(controller = controller, modifier = Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun AccountListPane(
    controller: AccountDialogController,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(end = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(controller.accounts, key = { it.identifier }) { account ->
            AccountRow(
                account = account,
                selected = controller.selectedAccount == account,
                refreshing = controller.isRefreshing(account),
                uploadingSkin = controller.isUploadingSkin(account),
                controller = controller
            )
        }
    }
}

@Composable
private fun AccountSidePane(
    controller: AccountDialogController,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.elevatedCardColors(),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            OutlinedButton(
                onClick = { controller.addOfflineAccount() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.feature_account_ic_person_add),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = AppEnv.getString("account_methods_offline"),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { controller.addMicrosoftAccount() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.feature_account_ic_microsoft),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = AppEnv.getString("account_methods_microsoft"),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center
                )
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                items(controller.servers, key = { it.url }) { server ->
                    ServerRow(server = server, controller = controller)
                }
            }
            OutlinedButton(
                onClick = { controller.addAuthServer() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.feature_account_ic_add),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = AppEnv.getString("account_create_server"),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun AccountRow(
    account: Account,
    selected: Boolean,
    refreshing: Boolean,
    uploadingSkin: Boolean,
    controller: AccountDialogController
) {
    val title = rememberAccountTitle(account)
    val subtitle = rememberAccountSubtitle(account)
    val portable by remember(account) { account.portableProperty() }.observeAsStateWithLifecycle()
    val canUploadSkin = rememberCanUploadSkin(account)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { controller.select(account) },
        colors = CardDefaults.outlinedCardColors(),
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        elevation = CardDefaults.outlinedCardElevation(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, top = 8.dp, end = 10.dp, bottom = 2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AccountAvatar(account)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3
                    )
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { controller.togglePortable(account) }) {
                    Icon(
                        painter = painterResource(
                            if (portable) R.drawable.feature_account_ic_earth
                            else R.drawable.feature_account_ic_portable
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (canUploadSkin) {
                    if (uploadingSkin) {
                        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        }
                    } else {
                        IconButton(onClick = { controller.uploadSkin(account) }) {
                            Icon(
                                painter = painterResource(R.drawable.feature_account_ic_skin),
                                contentDescription = AppEnv.getString("account_skin_upload"),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                if (refreshing) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                } else {
                    IconButton(onClick = { controller.refresh(account) }) {
                        Icon(
                            painter = painterResource(R.drawable.feature_account_ic_refresh),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                IconButton(onClick = { controller.remove(account) }) {
                    Icon(
                        painter = painterResource(R.drawable.feature_account_ic_delete),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountAvatar(account: Account) {
    val density = LocalDensity.current
    val sizePx = remember(density) { with(density) { 40.dp.roundToPx() } }
    val binding = remember(account, sizePx) { TexturesLoader.avatarBinding(account, sizePx) }
    val drawable by binding.observeAsStateWithLifecycle()
    DisposableEffect(binding) {
        onDispose { binding.dispose() }
    }
    val bitmap = drawable?.toBitmap(sizePx, sizePx)
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.size(40.dp)
        )
    } else {
        Box(modifier = Modifier.size(40.dp))
    }
}

@Composable
private fun rememberAccountTitle(account: Account): String {
    val binding = remember(account) {
        BindingMapping.of(account) { acc: Account -> acc.character }
    }
    val character by binding.observeAsStateWithLifecycle()
    DisposableEffect(binding) {
        onDispose { binding.dispose() }
    }
    val name = character ?: ""
    val username = account.username.orEmpty()
    return if (account is OfflineAccount || username.isEmpty()) name else "$username - $name"
}

@Composable
private fun rememberAccountSubtitle(account: Account): String {
    val context = LocalContext.current
    val loginTypeName = remember(account) {
        Accounts.getLocalizedLoginTypeName(context, Accounts.getAccountFactory(account))
    }
    if (account is AuthlibInjectorAccount) {
        val server = account.server
        val binding = remember(server) {
            BindingMapping.of(server) { s: AuthlibInjectorServer -> s.name }
        }
        val serverName by binding.observeAsStateWithLifecycle()
        DisposableEffect(binding) {
            onDispose { binding.dispose() }
        }
        return "$loginTypeName, ${AppEnv.getString("account_injector_server")}: ${serverName.orEmpty()}"
    }
    return loginTypeName
}

@Composable
private fun rememberCanUploadSkin(account: Account): Boolean {
    return when (account) {
        is AuthlibInjectorAccount -> {
            val profile = remember(account) {
                account.yggdrasilService.profileRepository.binding(account.uuid)
            }
            val binding = remember(profile) {
                createBooleanBinding(Callable {
                    val optional = profile.get()
                    if (optional.isPresent) {
                        AuthlibInjectorAccount.getUploadableTextures(optional.get()).contains(TextureType.SKIN)
                    } else {
                        false
                    }
                }, profile)
            }
            val value by binding.observeAsStateWithLifecycle()
            DisposableEffect(binding) {
                onDispose { binding.dispose() }
            }
            value
        }
        is YggdrasilAccount, is OfflineAccount, is MicrosoftAccount -> true
        else -> false
    }
}

@Composable
private fun ServerRow(
    server: AuthlibInjectorServer,
    controller: AccountDialogController
) {
    val binding = remember(server) {
        BindingMapping.of(server) { s: AuthlibInjectorServer -> s.name }
    }
    val serverName by binding.observeAsStateWithLifecycle()
    DisposableEffect(binding) {
        onDispose { binding.dispose() }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { controller.addServerAccount(server) }
            .padding(start = 8.dp, top = 6.dp, end = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.feature_account_ic_server),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = serverName ?: server.url,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = server.url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = { controller.removeServer(server) }) {
            Icon(
                painter = painterResource(R.drawable.feature_account_ic_close),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

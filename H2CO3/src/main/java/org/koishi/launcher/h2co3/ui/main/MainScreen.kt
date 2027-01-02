package org.koishi.launcher.h2co3.ui.main

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import org.koishi.launcher.h2co3.compose.H2CO3Progress
import org.koishi.launcher.h2co3.compose.observeAsStateWithLifecycle
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.game.TexturesLoader
import org.koishi.launcher.h2co3.setting.Accounts
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.auth.Account
import org.koishi.launcher.h2co3core.auth.authlibinjector.AuthlibInjectorAccount
import org.koishi.launcher.h2co3core.auth.yggdrasil.TextureModel
import org.koishi.launcher.h2co3core.util.fakefx.BindingMapping

@Composable
fun MainScreen(controller: MainController) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 1200.dp)
                .fillMaxSize()
        ) {
            if (maxWidth >= 600.dp) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .weight(0.58f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TestVersionCard()
                        AnnouncementCard(controller)
                    }
                    Column(
                        modifier = Modifier
                            .weight(0.42f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VersionCard(controller)
                        AccountCard(controller)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TestVersionCard()
                    AnnouncementCard(controller)
                    VersionCard(controller)
                    AccountCard(controller)
                }
            }
        }
    }
}

@Composable
private fun NotificationBadge() {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.feature_main_ic_notification),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
private fun TestVersionCard() {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NotificationBadge()
                Spacer(Modifier.width(15.dp))
                Text(
                    text = stringResource(R.string.feature_main_app_name),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                    color = MaterialTheme.colorScheme.onError,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(13.dp))
            Text(
                text = stringResource(R.string.feature_main_test_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onError
            )
        }
    }
}

@Composable
private fun AnnouncementCard(controller: MainController) {
    val announcement = controller.announcement ?: return
    var confirmHide by remember { mutableStateOf(false) }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NotificationBadge()
                Spacer(Modifier.width(15.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = controller.announcementTitle,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = controller.announcementDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(13.dp))
            Text(
                text = controller.announcementContent,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(13.dp))
            Button(
                onClick = {
                    if (announcement.isSignificant) {
                        confirmHide = true
                    } else {
                        controller.hideAnnouncement()
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(text = stringResource(R.string.button_hide), textAlign = TextAlign.Center)
            }
        }
    }

    if (confirmHide) {
        AlertDialog(
            onDismissRequest = { },
            modifier = Modifier.widthIn(min = 280.dp, max = 480.dp),
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false
            ),
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmHide = false
                        controller.hideAnnouncement()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = stringResource(R.string.feature_main_dialog_positive), textAlign = TextAlign.Center)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmHide = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = stringResource(R.string.feature_main_dialog_negative), textAlign = TextAlign.Center)
                }
            },
            text = {
                Text(text = stringResource(R.string.announcement_significant))
            }
        )
    }
}

@Composable
private fun VersionIcon(icon: Drawable?) {
    val fallback = remember { AppEnv.getDrawable("img_grass") }
    val current = icon ?: fallback
    val bitmap = remember(current) {
        current?.let { runCatching { it.toBitmap(96, 96) }.getOrNull() }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            contentScale = ContentScale.Fit
        )
    } else {
        Box(Modifier.size(40.dp))
    }
}

@Composable
private fun VersionCard(controller: MainController) {
    val loading = controller.versionLoading
    val name = controller.versionName
    val hint = controller.versionHint
    val icon = controller.versionIcon

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(13.dp)) {
            if (loading) {
                H2CO3Progress(progress = null, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable { controller.showVersionDialog() }
            ) {
                VersionIcon(icon)
                Spacer(Modifier.width(15.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.feature_main_version_manage),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { controller.launchGame() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(text = stringResource(R.string.launch_h2co3), textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(6.dp))
            ExecuteJarButton(
                onClick = { controller.startJarExecutor() },
                onLongClick = { controller.showJarExecuteDialog() }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExecuteJarButton(onClick: () -> Unit, onLongClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = ButtonDefaults.shape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.jar_execute),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun AccountCard(controller: MainController) {
    val accountState = Accounts.selectedAccountProperty().observeAsStateWithLifecycle()
    val account = accountState.value
    val density = LocalDensity.current
    val avatarPx = remember(density) { with(density) { 30.dp.roundToPx() } }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(13.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable { controller.showAccountDialog() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                AccountAvatar(account, avatarPx, controller.avatarRevision)
                Spacer(Modifier.width(15.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (account == null) {
                        Text(
                            text = stringResource(R.string.account_state_no_account),
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.account_state_add),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        AccountLabels(account)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { controller.showAccountDialog() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(text = stringResource(R.string.feature_main_version_manage), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun AccountLabels(account: Account) {
    val context = LocalContext.current
    val nameBinding = remember(account) {
        BindingMapping.of(account) { acc: Account -> acc.character }
    }
    val name by nameBinding.observeAsStateWithLifecycle()
    DisposableEffect(nameBinding) {
        onDispose { nameBinding.dispose() }
    }
    val subtitle = remember(account) {
        if (account is AuthlibInjectorAccount) {
            account.server.name
        } else {
            Accounts.getLocalizedLoginTypeName(context, Accounts.getAccountFactory(account))
        }
    }

    Text(
        text = name ?: "",
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(Modifier.height(2.dp))
    Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun AccountAvatar(account: Account?, sizePx: Int, revision: Int) {
    val bitmap: Bitmap? = if (account == null) {
        remember(sizePx) {
            TexturesLoader.toAvatar(
                TexturesLoader.getDefaultSkin(TextureModel.ALEX).image(),
                sizePx
            )
        }
    } else {
        val binding = remember(account, sizePx, revision) {
            TexturesLoader.avatarBinding(account, sizePx)
        }
        val drawable by binding.observeAsStateWithLifecycle()
        DisposableEffect(binding) {
            onDispose { binding.dispose() }
        }
        (drawable as? BitmapDrawable)?.bitmap
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            contentScale = ContentScale.Fit
        )
    } else {
        Box(Modifier.size(40.dp))
    }
}

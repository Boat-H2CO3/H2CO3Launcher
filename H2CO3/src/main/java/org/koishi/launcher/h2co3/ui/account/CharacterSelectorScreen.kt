package org.koishi.launcher.h2co3.ui.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import org.koishi.launcher.h2co3.compose.observeAsStateWithLifecycle
import org.koishi.launcher.h2co3.game.TexturesLoader
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.auth.yggdrasil.GameProfile
import org.koishi.launcher.h2co3core.auth.yggdrasil.YggdrasilService

@Composable
fun CharacterSelectorScreen(
    controller: CharacterSelectorController,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .padding(16.dp)
            .widthIn(min = 280.dp, max = 340.dp)
    ) {
        Text(
            text = AppEnv.getString("account_select_character"),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState())
        ) {
            controller.profiles.forEach { profile ->
                CharacterRow(
                    service = controller.service,
                    profile = profile,
                    onClick = { controller.select(profile) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { controller.cancel() },
            modifier = Modifier.heightIn(min = 48.dp).fillMaxWidth()
        ) {
            Text(AppEnv.getString("dialog_negative"))
        }
    }
}

@Composable
private fun CharacterRow(
    service: YggdrasilService,
    profile: GameProfile,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val sizePx = remember(density) { with(density) { 30.dp.roundToPx() } }
    val binding = remember(service, profile.id, sizePx) {
        TexturesLoader.avatarBinding(service, profile.id, sizePx)
    }
    val drawable by binding.observeAsStateWithLifecycle()
    DisposableEffect(binding) {
        onDispose { binding.dispose() }
    }
    val bitmap = drawable?.toBitmap(sizePx, sizePx)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(30.dp)
            )
        } else {
            Box(modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = profile.name,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

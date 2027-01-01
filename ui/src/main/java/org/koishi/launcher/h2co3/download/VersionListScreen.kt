package org.koishi.launcher.h2co3.download

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.ui.R
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.download.RemoteVersion
import org.koishi.launcher.h2co3core.download.fabric.FabricAPIRemoteVersion
import org.koishi.launcher.h2co3core.download.fabric.FabricRemoteVersion
import org.koishi.launcher.h2co3core.download.forge.ForgeRemoteVersion
import org.koishi.launcher.h2co3core.download.game.GameRemoteVersion
import org.koishi.launcher.h2co3core.download.liteloader.LiteLoaderRemoteVersion
import org.koishi.launcher.h2co3core.download.neoforge.NeoForgeRemoteVersion
import org.koishi.launcher.h2co3core.download.optifine.OptiFineRemoteVersion
import org.koishi.launcher.h2co3core.download.quilt.QuiltAPIRemoteVersion
import org.koishi.launcher.h2co3core.download.quilt.QuiltRemoteVersion

@Composable
fun VersionListScreen(
    controller: VersionListController,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        if (controller.showTypeFilters) {
            FilterBar(controller)
            Spacer(modifier = Modifier.size(10.dp))
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when {
                controller.loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                controller.failed -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        IconButton(
                            onClick = { controller.refreshList() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.feature_download_ic_refresh),
                                contentDescription = AppEnv.getString("action_refresh")
                            )
                        }
                        Text(
                            text = AppEnv.getString("action_refresh"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                controller.items.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.ui_state_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).padding(16.dp)
                    )
                }

                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(
                            controller.items,
                            key = { index, item -> "${item.version}|$index" }
                        ) { _, item ->
                            VersionRow(
                                item = item,
                                onClick = { controller.selectVersion(item.version) },
                                onWikiClick = { controller.openWiki(item.version) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterBar(controller: VersionListController) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterCheck(
                    label = AppEnv.getString("version_game_release"),
                    checked = controller.checkRelease,
                    onCheckedChange = { controller.setRelease(it) }
                )
                FilterCheck(
                    label = AppEnv.getString("version_game_snapshot"),
                    checked = controller.checkSnapshot,
                    onCheckedChange = { controller.setSnapshot(it) }
                )
                FilterCheck(
                    label = AppEnv.getString("version_game_old"),
                    checked = controller.checkOld,
                    onCheckedChange = { controller.setOld(it) }
                )
            }
            if (controller.showSearch) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = controller.search,
                        onValueChange = { controller.updateSearch(it) },
                        singleLine = true,
                        placeholder = { Text(AppEnv.getString("search")) },
                        textStyle = TextStyle(fontSize = 13.sp),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = { controller.refreshList() },
                        enabled = !controller.loading,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.feature_download_ic_refresh),
                            contentDescription = AppEnv.getString("action_refresh")
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(
                        onClick = { controller.refreshList() },
                        enabled = !controller.loading,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.feature_download_ic_refresh),
                            contentDescription = AppEnv.getString("action_refresh")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterCheck(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(
            text = label,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 4.dp)
        )
    }
}

@Composable
private fun VersionRow(
    item: RemoteVersionItem,
    onClick: () -> Unit,
    onWikiClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(iconRes(item.version)),
                contentDescription = null,
                modifier = Modifier.size(32.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = item.title,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (item.tag.isNotBlank()) {
                    Text(
                        text = item.tag,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .background(
                                MaterialTheme.colorScheme.surface,
                                RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                if (item.date != null) {
                    Text(
                        text = item.date,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (item.wikiVisible) {
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = onWikiClick,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.feature_download_ic_wiki),
                        contentDescription = null
                    )
                }
            }
        }
    }
}

@DrawableRes
private fun iconRes(version: RemoteVersion): Int {
    return when {
        version is LiteLoaderRemoteVersion -> R.drawable.feature_download_img_chicken
        version is OptiFineRemoteVersion -> R.drawable.feature_download_img_optifine
        version is ForgeRemoteVersion -> R.drawable.feature_download_img_forge
        version is NeoForgeRemoteVersion -> R.drawable.feature_download_img_neoforge
        version is FabricRemoteVersion || version is FabricAPIRemoteVersion ->
            R.drawable.feature_download_img_fabric
        version is QuiltRemoteVersion || version is QuiltAPIRemoteVersion ->
            R.drawable.feature_download_img_quilt
        version is GameRemoteVersion -> when (version.versionType) {
            RemoteVersion.Type.RELEASE -> R.drawable.feature_download_img_grass
            RemoteVersion.Type.SNAPSHOT -> R.drawable.feature_download_img_command
            else -> R.drawable.feature_download_img_craft_table
        }
        else -> R.drawable.feature_download_img_grass
    }
}

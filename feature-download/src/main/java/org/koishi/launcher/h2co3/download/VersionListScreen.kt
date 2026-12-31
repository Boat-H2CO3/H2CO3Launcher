package org.koishi.launcher.h2co3.download

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.feature.download.R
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
            Box(modifier = Modifier.size(10.dp))
        }
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                controller.loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                controller.failed -> {
                    IconButton(
                        onClick = { controller.refreshList() },
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.feature_download_ic_refresh),
                            contentDescription = null
                        )
                    }
                }

                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(controller.items) { item ->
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

@Composable
private fun FilterBar(controller: VersionListController) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterCheck(
                label = AppEnv.getString("version_game_release"),
                checked = controller.checkRelease,
                onCheckedChange = { controller.setRelease(it) }
            )
            Box(modifier = Modifier.size(10.dp))
            FilterCheck(
                label = AppEnv.getString("version_game_snapshot"),
                checked = controller.checkSnapshot,
                onCheckedChange = { controller.setSnapshot(it) }
            )
            Box(modifier = Modifier.size(10.dp))
            FilterCheck(
                label = AppEnv.getString("version_game_old"),
                checked = controller.checkOld,
                onCheckedChange = { controller.setOld(it) }
            )
            if (controller.showSearch) {
                Box(modifier = Modifier.size(10.dp))
                OutlinedTextField(
                    value = controller.search,
                    onValueChange = { controller.updateSearch(it) },
                    singleLine = true,
                    placeholder = { Text(AppEnv.getString("search")) },
                    textStyle = TextStyle(fontSize = 13.sp),
                    modifier = Modifier.weight(1f)
                )
            } else {
                Box(modifier = Modifier.weight(1f))
            }
            Box(modifier = Modifier.size(10.dp))
            IconButton(
                onClick = { controller.refreshList() },
                enabled = !controller.loading
            ) {
                Icon(
                    painter = painterResource(R.drawable.feature_download_ic_refresh),
                    contentDescription = null
                )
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
        modifier = Modifier.clickable { onCheckedChange(!checked) }
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(text = label, fontSize = 13.sp)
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
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(iconRes(item.version)),
                contentDescription = null,
                modifier = Modifier.size(30.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.title,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = item.tag,
                        fontSize = 11.sp,
                        maxLines = 1,
                        modifier = Modifier
                            .padding(start = 10.dp)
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (item.wikiVisible) {
                IconButton(onClick = onWikiClick) {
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

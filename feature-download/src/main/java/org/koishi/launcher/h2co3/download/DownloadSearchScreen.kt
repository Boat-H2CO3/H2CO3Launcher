package org.koishi.launcher.h2co3.download

import android.widget.ImageView
import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bumptech.glide.Glide
import org.koishi.launcher.h2co3.feature.download.R
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun DownloadSearchScreen(
    controller: DownloadSearchController,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        SearchPanel(
            controller = controller,
            modifier = Modifier.weight(0.3f).fillMaxHeight()
        )
        ResultPanel(
            controller = controller,
            modifier = Modifier.weight(0.7f).fillMaxHeight().padding(start = 10.dp)
        )
    }
}

@Composable
private fun SearchPanel(
    controller: DownloadSearchController,
    modifier: Modifier = Modifier
) {
    val enabled = !controller.loading
    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = AppEnv.getString("mods_name"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedTextField(
                value = controller.nameFilter,
                onValueChange = { controller.nameFilter = it },
                singleLine = true,
                enabled = enabled,
                placeholder = {
                    Text(
                        if (controller.supportChinese) {
                            AppEnv.getString("search_hint_chinese")
                        } else {
                            AppEnv.getString("search_hint_english")
                        }
                    )
                },
                textStyle = TextStyle(fontSize = 13.sp),
                modifier = Modifier.fillMaxWidth()
            )
            if (controller.sources.size > 1) {
                SelectorField(
                    title = AppEnv.getString("settings_launcher_download_source"),
                    options = controller.sources,
                    selectedIndex = controller.selectedSourceIndex,
                    enabled = enabled,
                    onSelect = { controller.selectSource(it) }
                )
            }
            SelectorField(
                title = AppEnv.getString("world_game_version"),
                options = controller.gameVersions,
                selectedIndex = controller.selectedGameVersionIndex,
                enabled = enabled,
                onSelect = { controller.selectGameVersion(it) }
            )
            SelectorField(
                title = AppEnv.getString("mods_category"),
                options = controller.categories.map { it.label },
                selectedIndex = controller.selectedCategoryIndex,
                enabled = enabled,
                onSelect = { controller.selectCategory(it) }
            )
            SelectorField(
                title = AppEnv.getString("search_sort"),
                options = controller.sortLabels,
                selectedIndex = controller.selectedSortIndex,
                enabled = enabled,
                onSelect = { controller.selectSort(it) }
            )
        }
        if (controller.showInstallModpack) {
            Spacer(Modifier.size(10.dp))
            Button(
                onClick = { controller.installModpack() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(AppEnv.getString("install_modpack"))
            }
        }
        Spacer(Modifier.size(10.dp))
        Button(
            onClick = { controller.searchFromUi() },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(AppEnv.getString("search"))
        }
    }
}

@Composable
private fun SelectorField(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.size(4.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { expanded = true },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = options.getOrElse(selectedIndex) { "" }.ifEmpty { " " },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            DropdownMenu(
                expanded = expanded && enabled,
                onDismissRequest = { expanded = false }
            ) {
                options.forEachIndexed { index, option ->
                    DropdownMenuItem(
                        text = { Text(option.ifEmpty { " " }) },
                        onClick = {
                            expanded = false
                            onSelect(index)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultPanel(
    controller: DownloadSearchController,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = controller.pageLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp)
            )
            TextButton(onClick = { controller.previousPage() }) {
                Text(AppEnv.getString("search_previous_page"))
            }
            TextButton(onClick = { controller.nextPage() }) {
                Text(AppEnv.getString("search_next_page"))
            }
            TextButton(onClick = { controller.firstPage() }) {
                Text(AppEnv.getString("search_first_page"))
            }
            TextButton(onClick = { controller.lastPage() }) {
                Text(AppEnv.getString("search_last_page"))
            }
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            if (controller.loading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else if (controller.failed) {
                IconButton(
                    onClick = { controller.retry() },
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.feature_download_ic_refresh),
                        contentDescription = null
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        controller.results,
                        key = { it.mod.modID + ":" + it.mod.slug + ":" + it.mod.title }
                    ) { item ->
                        DownloadItemCard(controller, item)
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadItemCard(
    controller: DownloadSearchController,
    item: DownloadItem
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { controller.openAddon(item.mod) },
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AndroidView(
                factory = { context -> ImageView(context) },
                update = { imageView ->
                    if (item.iconUrl.isNullOrEmpty()) {
                        imageView.setImageDrawable(null)
                    } else {
                        Glide.with(imageView).load(item.iconUrl).into(imageView)
                    }
                },
                modifier = Modifier.size(30.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.tag.isNotEmpty()) {
                    Text(
                        text = item.tag,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

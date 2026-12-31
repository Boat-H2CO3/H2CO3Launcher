package org.koishi.launcher.h2co3.controller

import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import org.koishi.launcher.h2co3.feature.controller.R
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun ControllerRepoScreen(
    controller: ControllerRepoController,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 10.dp, top = 10.dp, end = 10.dp)
    ) {
        Text(
            text = AppEnv.getString("control_download"),
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .background(
                    MaterialTheme.colorScheme.surfaceVariant,
                    MaterialTheme.shapes.medium
                )
                .padding(top = 12.dp)
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 10.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.3f)
                    .fillMaxHeight()
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.shapes.medium
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    FilterLabel(AppEnv.getString("mods_name"))
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = controller.nameInput,
                        onValueChange = { controller.nameInput = it },
                        singleLine = true,
                        enabled = !controller.loading,
                        textStyle = TextStyle(fontSize = 13.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    FilterLabel(AppEnv.getString("settings_launcher_download_source"))
                    FilterDropdown(
                        selectedText = controller.sourceLabels[controller.sourceIndex],
                        options = controller.sourceLabels,
                        onSelect = { controller.setSource(it) },
                        enabled = !controller.loading
                    )
                    FilterLabel(AppEnv.getString("settings_launcher_language"))
                    FilterDropdown(
                        selectedText = controller.langLabels[controller.langIndex],
                        options = controller.langLabels,
                        onSelect = { controller.setLang(it) },
                        enabled = !controller.loading
                    )
                    FilterLabel(AppEnv.getString("mods_category"))
                    FilterDropdown(
                        selectedText = controller.categories
                            .firstOrNull { it.id == controller.selectedCategoryId }
                            ?.label
                            ?: controller.categories.firstOrNull()?.label.orEmpty(),
                        options = controller.categories.map { it.label },
                        onSelect = { index ->
                            controller.categories.getOrNull(index)?.let {
                                controller.setCategory(it.id)
                            }
                        },
                        enabled = !controller.loading
                    )
                    FilterLabel(AppEnv.getString("search_device"))
                    FilterDropdown(
                        selectedText = controller.deviceLabels[controller.deviceIndex],
                        options = controller.deviceLabels,
                        onSelect = { controller.setDevice(it) },
                        enabled = !controller.loading
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { controller.checkForUpdates() },
                    enabled = controller.checkEnabled,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = AppEnv.getString("update_check"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { controller.search() },
                    enabled = !controller.loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = AppEnv.getString("search"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(0.7f)
                    .fillMaxHeight()
                    .padding(start = 10.dp)
            ) {
                when {
                    controller.loading -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    controller.failed -> {
                        IconButton(
                            onClick = { controller.search() },
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.feature_controller_ic_refresh),
                                contentDescription = null
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(controller.items) { item ->
                                RepoItemRow(item = item) {
                                    controller.openDetail(item)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterLabel(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 10.dp)
    )
}

@Composable
private fun FilterDropdown(
    selectedText: String,
    options: List<String>,
    onSelect: (Int) -> Unit,
    enabled: Boolean
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = selectedText,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text("▾")
        }
        DropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false }
        ) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(index)
                    }
                )
            }
        }
    }
}

@Composable
private fun RepoItemRow(
    item: ControllerRepoItem,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.shapes.medium
            )
            .clickable(onClick = onClick)
            .padding(start = 10.dp, top = 8.dp, end = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RemoteImage(
            url = item.iconUrl,
            modifier = Modifier.size(30.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.name,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.categoryLabels.isNotEmpty()) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = item.categoryLabels.joinToString("   "),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .background(
                                MaterialTheme.colorScheme.surface,
                                MaterialTheme.shapes.small
                            )
                            .padding(start = 4.dp, top = 2.dp, end = 4.dp, bottom = 2.dp)
                    )
                }
            }
            Text(
                text = item.introduction,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RemoteImage(
    url: String,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { context ->
            ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
        },
        update = { imageView ->
            Glide.with(imageView)
                .load(url)
                .diskCacheStrategy(DiskCacheStrategy.NONE)
                .into(imageView)
        },
        modifier = modifier
    )
}

package org.koishi.launcher.h2co3.ui.controller

import androidx.compose.ui.layout.ContentScale
import org.koishi.launcher.h2co3.compose.H2CO3AsyncImage
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.util.AppEnv

@OptIn(ExperimentalLayoutApi::class)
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .background(
                    MaterialTheme.colorScheme.surfaceVariant,
                    MaterialTheme.shapes.medium
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = AppEnv.getString("control_download"),
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 10.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            val sideBySide = maxWidth >= 600.dp
            val filterPaneMaxHeight = maxHeight * 0.48f

            val filterPane: @Composable (Modifier) -> Unit = { paneModifier ->
                Column(modifier = paneModifier) {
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
                            selectedText = controller.sourceLabels.getOrElse(controller.sourceIndex) { "" },
                            options = controller.sourceLabels,
                            onSelect = { controller.setSource(it) },
                            enabled = !controller.loading
                        )
                        FilterLabel(AppEnv.getString("settings_launcher_language"))
                        FilterDropdown(
                            selectedText = controller.langLabels.getOrElse(controller.langIndex) { "" },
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
                            selectedText = controller.deviceLabels.getOrElse(controller.deviceIndex) { "" },
                            options = controller.deviceLabels,
                            onSelect = { controller.setDevice(it) },
                            enabled = !controller.loading
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { controller.checkForUpdates() },
                        enabled = controller.checkEnabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = AppEnv.getString("update_check"),
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { controller.search() },
                        enabled = !controller.loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = AppEnv.getString("search"),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            val resultPane: @Composable (Modifier) -> Unit = { paneModifier ->
                Box(modifier = paneModifier) {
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
                                    onClick = { controller.search() },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.feature_controller_ic_refresh),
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
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 10.dp)
                            ) {
                                itemsIndexed(
                                    controller.items,
                                    key = { index, item -> "${item.name}|${item.iconUrl}|$index" }
                                ) { _, item ->
                                    RepoItemRow(item = item) {
                                        controller.openDetail(item)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (sideBySide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    filterPane(Modifier.weight(0.3f).fillMaxHeight())
                    resultPane(
                        Modifier
                            .weight(0.7f)
                            .fillMaxHeight()
                            .padding(start = 10.dp)
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    filterPane(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = filterPaneMaxHeight)
                    )
                    resultPane(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(top = 8.dp)
                    )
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
        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Text(
                text = selectedText,
                fontSize = 12.sp,
                maxLines = 2,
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
                            fontSize = 13.sp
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepoItemRow(
    item: ControllerRepoItem,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.shapes.medium
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RemoteImage(
            url = item.iconUrl,
            modifier = Modifier.size(36.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.name,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (item.categoryLabels.isNotEmpty()) {
                    Text(
                        text = item.categoryLabels.joinToString("   "),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .background(
                                MaterialTheme.colorScheme.surface,
                                MaterialTheme.shapes.small
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = item.introduction,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4
            )
        }
    }
}

@Composable
private fun RemoteImage(
    url: String,
    modifier: Modifier = Modifier
) {
    H2CO3AsyncImage(
        model = url,
        modifier = modifier,
        contentScale = ContentScale.Fit
    )
}

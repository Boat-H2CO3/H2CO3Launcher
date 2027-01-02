package org.koishi.launcher.h2co3.ui.manage

import androidx.compose.ui.layout.ContentScale
import org.koishi.launcher.h2co3.compose.H2CO3AsyncImage
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModListScreen(
    controller: ModListController,
    modifier: Modifier = Modifier
) {
    val modded = controller.modded
    val loading = controller.loading
    val rows = controller.items

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        if (!modded) {
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, top = 10.dp, end = 10.dp)
            ) {
                Text(
                    text = stringResource(R.string.feature_manage_mods_not_modded),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .widthIn(max = 1200.dp)
                    .fillMaxSize()
            ) {
                val sideBySide = maxWidth >= 600.dp

                val searchField: @Composable (Modifier) -> Unit = { fieldModifier ->
                    BasicTextField(
                        value = controller.searchText,
                        onValueChange = { controller.updateSearchText(it) },
                        enabled = !loading,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = fieldModifier
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                }

                val listContent: @Composable (Modifier) -> Unit = { paneModifier ->
                    Box(modifier = paneModifier) {
                        when {
                            loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            rows.isEmpty() -> Text(
                                text = stringResource(R.string.ui_state_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.align(Alignment.Center).padding(16.dp)
                            )
                            else -> LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(rows, key = { row -> row.localModFile }) { row ->
                                    ModListItem(controller, row)
                                }
                            }
                        }
                    }
                }

                val hasSelection = rows.any { it.selected }

                if (sideBySide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 10.dp, top = 10.dp, end = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(0.3f).fillMaxHeight()) {
                            searchField(Modifier.fillMaxWidth().heightIn(min = 48.dp))
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { controller.search() },
                                enabled = !loading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(text = stringResource(R.string.feature_manage_search), textAlign = TextAlign.Center)
                            }
                            Spacer(Modifier.weight(1f))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (hasSelection) {
                                    Button(
                                        onClick = { controller.checkUpdates(true) },
                                        enabled = !loading,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Text(text = stringResource(R.string.feature_manage_mods_check_updates), textAlign = TextAlign.Center)
                                    }
                                    OutlinedButton(
                                        onClick = { controller.requestRemove() },
                                        enabled = !loading,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.feature_manage_button_remove),
                                            color = MaterialTheme.colorScheme.error,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    Button(
                                        onClick = { controller.selectAll() },
                                        enabled = !loading,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Text(text = stringResource(R.string.feature_manage_button_select_all), textAlign = TextAlign.Center)
                                    }
                                    Button(
                                        onClick = { controller.cancelSelection() },
                                        enabled = !loading,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Text(text = stringResource(R.string.feature_manage_button_cancel), textAlign = TextAlign.Center)
                                    }
                                } else {
                                    Button(
                                        onClick = { controller.add() },
                                        enabled = !loading,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Text(text = stringResource(R.string.feature_manage_mods_add), textAlign = TextAlign.Center)
                                    }
                                    Button(
                                        onClick = { controller.checkUpdates(false) },
                                        enabled = !loading,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Text(text = stringResource(R.string.feature_manage_mods_check_updates), textAlign = TextAlign.Center)
                                    }
                                    Button(
                                        onClick = { controller.refresh() },
                                        enabled = !loading,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Text(text = stringResource(R.string.feature_manage_action_refresh), textAlign = TextAlign.Center)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        listContent(Modifier.weight(0.7f).fillMaxHeight())
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 10.dp, top = 10.dp, end = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            searchField(Modifier.weight(1f).heightIn(min = 48.dp))
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { controller.search() },
                                enabled = !loading,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(text = stringResource(R.string.feature_manage_search), textAlign = TextAlign.Center)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        listContent(Modifier.fillMaxWidth().weight(1f))
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (hasSelection) {
                                Button(
                                    onClick = { controller.checkUpdates(true) },
                                    enabled = !loading,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(text = stringResource(R.string.feature_manage_mods_check_updates), textAlign = TextAlign.Center)
                                }
                                OutlinedButton(
                                    onClick = { controller.requestRemove() },
                                    enabled = !loading,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.feature_manage_button_remove),
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Button(
                                    onClick = { controller.selectAll() },
                                    enabled = !loading,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(text = stringResource(R.string.feature_manage_button_select_all), textAlign = TextAlign.Center)
                                }
                                Button(
                                    onClick = { controller.cancelSelection() },
                                    enabled = !loading,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(text = stringResource(R.string.feature_manage_button_cancel), textAlign = TextAlign.Center)
                                }
                            } else {
                                Button(
                                    onClick = { controller.add() },
                                    enabled = !loading,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(text = stringResource(R.string.feature_manage_mods_add), textAlign = TextAlign.Center)
                                }
                                Button(
                                    onClick = { controller.checkUpdates(false) },
                                    enabled = !loading,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(text = stringResource(R.string.feature_manage_mods_check_updates), textAlign = TextAlign.Center)
                                }
                                Button(
                                    onClick = { controller.refresh() },
                                    enabled = !loading,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(text = stringResource(R.string.feature_manage_action_refresh), textAlign = TextAlign.Center)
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
private fun ModListItem(
    controller: ModListController,
    row: ModRow
) {
    LaunchedEffect(row.localModFile) {
        controller.ensureRemoteInfo(row)
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { controller.toggleSelected(row) },
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = if (row.selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = row.active,
                onCheckedChange = { active -> controller.setActive(row, active) }
            )
            val iconUrl = row.remoteIconUrl
            if (iconUrl != null) {
                Spacer(Modifier.width(4.dp))
                RemoteModIcon(iconUrl = iconUrl, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.remoteTitle ?: row.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (row.tag.isNotEmpty()) {
                    Text(
                        text = row.tag,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = row.subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (row.hasOldFiles) {
                IconButton(
                    onClick = { controller.showRollback(row) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.feature_manage_ic_restore),
                        contentDescription = null
                    )
                }
            }
            IconButton(
                onClick = { controller.showInfo(row) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.feature_manage_ic_info),
                    contentDescription = null
                )
            }
        }
    }
}

@Composable
private fun RemoteModIcon(
    iconUrl: String,
    modifier: Modifier = Modifier
) {
    H2CO3AsyncImage(
        model = iconUrl,
        modifier = modifier,
        contentScale = ContentScale.Crop
    )
}

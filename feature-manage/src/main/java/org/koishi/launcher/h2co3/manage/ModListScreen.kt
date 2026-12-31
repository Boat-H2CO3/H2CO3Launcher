package org.koishi.launcher.h2co3.manage

import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bumptech.glide.Glide
import org.koishi.launcher.h2co3.feature.manage.R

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
            .background(MaterialTheme.colorScheme.background)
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
                    modifier = Modifier.padding(10.dp)
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 10.dp, top = 10.dp, end = 10.dp)
            ) {
                Column(modifier = Modifier.weight(0.3f).fillMaxHeight()) {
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surface,
                                RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { controller.search() },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = stringResource(R.string.feature_manage_search))
                    }
                    Spacer(Modifier.weight(1f))
                    val hasSelection = rows.any { it.selected }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (hasSelection) {
                            Button(
                                onClick = { controller.checkUpdates(true) },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(text = stringResource(R.string.feature_manage_mods_check_updates))
                            }
                            Button(
                                onClick = { controller.requestRemove() },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(text = stringResource(R.string.feature_manage_button_remove))
                            }
                            Button(
                                onClick = { controller.selectAll() },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(text = stringResource(R.string.feature_manage_button_select_all))
                            }
                            Button(
                                onClick = { controller.cancelSelection() },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(text = stringResource(R.string.feature_manage_button_cancel))
                            }
                        } else {
                            Button(
                                onClick = { controller.add() },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(text = stringResource(R.string.feature_manage_mods_add))
                            }
                            Button(
                                onClick = { controller.checkUpdates(false) },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(text = stringResource(R.string.feature_manage_mods_check_updates))
                            }
                            Button(
                                onClick = { controller.refresh() },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(text = stringResource(R.string.feature_manage_action_refresh))
                            }
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(0.7f).fillMaxHeight()) {
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else {
                        LazyColumn(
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.remoteTitle ?: row.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (row.tag.isNotEmpty()) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = row.tag,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = row.subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (row.hasOldFiles) {
                IconButton(onClick = { controller.showRollback(row) }) {
                    Icon(
                        painter = painterResource(R.drawable.feature_manage_ic_restore),
                        contentDescription = null
                    )
                }
            }
            IconButton(onClick = { controller.showInfo(row) }) {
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
    AndroidView(
        factory = { context ->
            ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
        },
        update = { imageView ->
            Glide.with(imageView).load(iconUrl).into(imageView)
        },
        modifier = modifier
    )
}

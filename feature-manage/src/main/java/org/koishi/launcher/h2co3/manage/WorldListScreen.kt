package org.koishi.launcher.h2co3.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.feature.manage.R

@Composable
fun WorldListScreen(
    controller: WorldListController,
    modifier: Modifier = Modifier
) {
    val loading = controller.loading
    val showAll = controller.showAll
    val rows = controller.items

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 10.dp, top = 10.dp, end = 10.dp)
    ) {
        Column(modifier = Modifier.weight(0.3f).fillMaxHeight()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !loading) { controller.updateShowAll(!showAll) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = showAll,
                    onCheckedChange = { controller.updateShowAll(it) },
                    enabled = !loading
                )
                Text(
                    text = stringResource(R.string.world_show_all),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { controller.add() },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = stringResource(R.string.world_add))
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { controller.refresh() },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = stringResource(R.string.feature_manage_action_refresh))
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(modifier = Modifier.weight(0.7f).fillMaxHeight()) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 10.dp)
                ) {
                    items(rows, key = { row -> row.world.getFile().toString() }) { row ->
                        WorldListRow(
                            row = row,
                            onClick = { controller.showInfo(row) },
                            onManageDatapacks = { controller.manageDatapacks(row) },
                            onExport = { controller.exportWorld(row) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldListRow(
    row: WorldRow,
    onClick: () -> Unit,
    onManageDatapacks: () -> Unit,
    onExport: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = row.subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onManageDatapacks) {
                Icon(
                    painter = painterResource(R.drawable.feature_manage_ic_settings),
                    contentDescription = null
                )
            }
            IconButton(onClick = onExport) {
                Icon(
                    painter = painterResource(R.drawable.feature_manage_ic_output),
                    contentDescription = null
                )
            }
        }
    }
}

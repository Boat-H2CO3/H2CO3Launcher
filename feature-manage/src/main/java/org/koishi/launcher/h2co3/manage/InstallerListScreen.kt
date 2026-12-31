package org.koishi.launcher.h2co3.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
fun InstallerListScreen(
    controller: InstallerListController,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 10.dp, top = 10.dp, end = 10.dp)
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(controller.items, key = { it.libraryId }) { row ->
                InstallerItemRow(controller, row)
            }
        }
        Button(
            onClick = { controller.installOffline() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = stringResource(R.string.feature_manage_installer_install_offline))
        }
    }
}

@Composable
private fun InstallerItemRow(
    controller: InstallerListController,
    row: InstallerRow
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = row.selectable) { controller.select(row) },
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(row.iconRes),
                contentDescription = null,
                modifier = Modifier.size(30.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = row.stateText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (row.removable) {
                IconButton(onClick = { controller.remove(row) }) {
                    Icon(
                        painter = painterResource(R.drawable.feature_manage_ic_close),
                        contentDescription = null
                    )
                }
            }
            if (row.selectable) {
                IconButton(onClick = { controller.select(row) }) {
                    Icon(
                        painter = painterResource(
                            if (row.upgradable) {
                                R.drawable.feature_manage_ic_update
                            } else {
                                R.drawable.feature_manage_ic_arrow_forward
                            }
                        ),
                        contentDescription = null
                    )
                }
            }
        }
    }
}

package org.koishi.launcher.h2co3.ui.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DatapackListScreen(
    controller: DatapackListController,
    modifier: Modifier = Modifier
) {
    val loading = controller.loading
    val rows = controller.items

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 1200.dp)
                .fillMaxSize()
        ) {
            val sideBySide = maxWidth >= 600.dp

            val removeButton: @Composable (Modifier) -> Unit = { btnModifier ->
                OutlinedButton(
                    onClick = { controller.requestRemove() },
                    enabled = !loading,
                    modifier = btnModifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.feature_manage_button_remove),
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
            }

            val listPane: @Composable (Modifier) -> Unit = { paneModifier ->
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
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 10.dp)
                        ) {
                            items(rows, key = { row -> row.pack }) { row ->
                                DatapackItem(
                                    row = row,
                                    onClick = { controller.toggleSelected(row) },
                                    onActiveChange = { active -> controller.setActive(row, active) }
                                )
                            }
                        }
                    }
                }
            }

            if (sideBySide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(start = 10.dp, top = 10.dp, end = 10.dp)
                ) {
                    Column(modifier = Modifier.weight(0.3f).fillMaxHeight()) {
                        removeButton(Modifier.fillMaxWidth())
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { controller.enableSelected() },
                            enabled = !loading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(text = stringResource(R.string.feature_manage_mods_enable), textAlign = TextAlign.Center)
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { controller.disableSelected() },
                            enabled = !loading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(text = stringResource(R.string.feature_manage_mods_disable), textAlign = TextAlign.Center)
                        }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = { controller.add() },
                            enabled = !loading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(text = stringResource(R.string.feature_manage_datapack_add), textAlign = TextAlign.Center)
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { controller.refresh() },
                            enabled = !loading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(text = stringResource(R.string.feature_manage_action_refresh), textAlign = TextAlign.Center)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    listPane(Modifier.weight(0.7f).fillMaxHeight())
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    listPane(Modifier.fillMaxWidth().weight(1f))
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        removeButton(Modifier)
                        Button(
                            onClick = { controller.enableSelected() },
                            enabled = !loading,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(text = stringResource(R.string.feature_manage_mods_enable), textAlign = TextAlign.Center)
                        }
                        Button(
                            onClick = { controller.disableSelected() },
                            enabled = !loading,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(text = stringResource(R.string.feature_manage_mods_disable), textAlign = TextAlign.Center)
                        }
                        Button(
                            onClick = { controller.add() },
                            enabled = !loading,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(text = stringResource(R.string.feature_manage_datapack_add), textAlign = TextAlign.Center)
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

@Composable
private fun DatapackItem(
    row: DatapackRow,
    onClick: () -> Unit,
    onActiveChange: (Boolean) -> Unit
) {
    Card(
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick),
        border = if (row.selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = row.active,
                onCheckedChange = onActiveChange
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = row.subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

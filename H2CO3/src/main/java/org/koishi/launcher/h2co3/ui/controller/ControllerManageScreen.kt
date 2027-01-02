package org.koishi.launcher.h2co3.ui.controller

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.compose.observeAsStateWithLifecycle
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.setting.Controller
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun ControllerManageScreen(
    controller: ControllerManageController,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        controller.loadIfNeeded()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 1200.dp)
                .fillMaxSize()
        ) {
            val sideBySide = maxWidth >= 600.dp
            val listPaneMaxHeight = maxHeight * 0.45f
            val listPane: @Composable (Modifier) -> Unit = { paneModifier ->
                Column(modifier = paneModifier) {
                    Text(
                        text = AppEnv.getString("control_list"),
                        fontSize = 12.sp,
                        maxLines = 2,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 10.dp, top = 5.dp, end = 10.dp),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = 10.dp)
                    ) {
                        itemsIndexed(
                            controller.controllers,
                            key = { index, item -> "${item.nameProperty().value}|$index" }
                        ) { _, item ->
                            ControllerListRow(
                                controller = item,
                                selected = item === controller.selected,
                                onSelect = { controller.selectController(item) },
                                onRemove = { controller.confirmRemove(item) }
                            )
                        }
                    }
                    ControllerActionRow(
                        iconRes = R.drawable.feature_controller_ic_import,
                        label = AppEnv.getString("control_import"),
                        onClick = { controller.importController() }
                    )
                    ControllerActionRow(
                        iconRes = R.drawable.feature_controller_ic_add,
                        label = AppEnv.getString("control_create"),
                        onClick = { controller.createController() }
                    )
                    ControllerActionRow(
                        iconRes = R.drawable.feature_controller_ic_download,
                        label = AppEnv.getString("control_download"),
                        onClick = { controller.openRepository() }
                    )
                }
            }

            val detailPane: @Composable (Modifier) -> Unit = { paneModifier ->
                Box(modifier = paneModifier) {
                    val selected = controller.selected
                    if (selected != null) {
                        ControllerDetail(
                            selected = selected,
                            controller = controller
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.ui_state_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.Center).padding(16.dp)
                        )
                    }
                }
            }

            if (sideBySide) {
                Row(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                    listPane(Modifier.weight(0.3f).fillMaxHeight())
                    Spacer(Modifier.width(10.dp))
                    detailPane(Modifier.weight(0.7f).fillMaxHeight())
                }
            } else {
                Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                    listPane(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = listPaneMaxHeight)
                    )
                    Spacer(Modifier.height(8.dp))
                    detailPane(Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ControllerListRow(
    controller: Controller,
    selected: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit
) {
    val name = controller.nameProperty().observeAsStateWithLifecycle().value ?: ""
    val version = controller.versionProperty().observeAsStateWithLifecycle().value ?: ""

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = version,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        IconButton(
            onClick = onRemove,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.feature_controller_ic_close),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ControllerActionRow(
    iconRes: Int,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ControllerDetail(
    selected: Controller,
    controller: ControllerManageController
) {
    val name = selected.nameProperty().observeAsStateWithLifecycle().value ?: ""
    val version = selected.versionProperty().observeAsStateWithLifecycle().value ?: ""
    val author = selected.authorProperty().observeAsStateWithLifecycle().value ?: ""
    val description = selected.descriptionProperty().observeAsStateWithLifecycle().value ?: ""

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                ControllerInfoRow(AppEnv.getString("control_info_name"), name)
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                ControllerInfoRow(AppEnv.getString("control_info_version"), version)
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                ControllerInfoRow(AppEnv.getString("control_info_author"), author)
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    Text(
                        text = AppEnv.getString("control_info_description"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = description,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { controller.uploadSelected() },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    text = AppEnv.getString("control_upload"),
                    textAlign = TextAlign.Center
                )
            }
            Button(
                onClick = { controller.shareSelected() },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    text = AppEnv.getString("control_share"),
                    textAlign = TextAlign.Center
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { controller.editSelectedInfo() },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Text(AppEnv.getString("control_info_edit"), textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { controller.editSelectedController() },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Text(AppEnv.getString("control_edit"), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ControllerInfoRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = 72.dp, max = 140.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

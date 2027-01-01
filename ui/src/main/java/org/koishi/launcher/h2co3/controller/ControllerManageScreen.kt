package org.koishi.launcher.h2co3.controller

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.compose.observeAsStateWithLifecycle
import org.koishi.launcher.h2co3.ui.R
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

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(0.3f)
                .fillMaxHeight()
        ) {
            Text(
                text = AppEnv.getString("control_list"),
                fontSize = 11.sp,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = 10.dp, top = 5.dp, end = 10.dp),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline
            )
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 10.dp)
            ) {
                items(controller.controllers) { item ->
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
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(0.7f)
                .fillMaxHeight()
        ) {
            val selected = controller.selected
            if (selected != null) {
                ControllerDetail(
                    selected = selected,
                    controller = controller
                )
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
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
            )
            .clickable(onClick = onSelect)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = version,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        IconButton(
            onClick = onRemove,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.feature_controller_ic_close),
                contentDescription = null,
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
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                ControllerInfoRow(AppEnv.getString("control_info_version"), version)
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                ControllerInfoRow(AppEnv.getString("control_info_author"), author)
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                ) {
                    Text(
                        text = AppEnv.getString("control_info_description"),
                        maxLines = 1
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(text = description, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { controller.uploadSelected() },
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = AppEnv.getString("control_upload"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            Button(
                onClick = { controller.shareSelected() },
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = AppEnv.getString("control_share"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { controller.editSelectedInfo() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(AppEnv.getString("control_info_edit"))
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { controller.editSelectedController() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(AppEnv.getString("control_edit"))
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
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            maxLines = 1
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

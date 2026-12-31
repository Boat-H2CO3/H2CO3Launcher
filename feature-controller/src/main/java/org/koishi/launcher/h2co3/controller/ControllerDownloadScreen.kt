package org.koishi.launcher.h2co3.controller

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import android.widget.ImageView
import com.bumptech.glide.Glide
import org.koishi.launcher.h2co3.feature.controller.R
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun ControllerDownloadScreen(
    controller: ControllerDownloadController,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 10.dp, top = 10.dp, end = 10.dp)
    ) {
        when {
            controller.loading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            controller.failed -> {
                IconButton(
                    onClick = { controller.load() },
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.feature_controller_ic_refresh),
                        contentDescription = null
                    )
                }
            }
            else -> {
                val detail = controller.detail
                if (detail != null) {
                    DetailContent(controller, detail)
                }
            }
        }
    }

    if (controller.showHistory) {
        val history = controller.detail?.history.orEmpty()
        AlertDialog(
            onDismissRequest = { },
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            ),
            title = { Text(AppEnv.getString("control_download_history")) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 180.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    history.forEach { version ->
                        Text(
                            text = version.versionName,
                            color = Color.Gray,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { controller.selectHistory(version.versionCode) }
                                .padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = { },
            dismissButton = {
                TextButton(onClick = { controller.dismissHistory() }) {
                    Text(AppEnv.getString("dialog_negative"))
                }
            }
        )
    }
}

@Composable
private fun DetailContent(
    controller: ControllerDownloadController,
    detail: ControllerDownloadDetail
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    MaterialTheme.colorScheme.surfaceVariant,
                    MaterialTheme.shapes.medium
                )
                .padding(start = 10.dp, top = 8.dp, end = 10.dp, bottom = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RemoteImage(
                    url = controller.header.iconUrl,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = controller.header.name,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = controller.header.categoriesText,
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
                    Text(
                        text = controller.header.introduction,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(end = 5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                items(detail.screenshotUrls) { url ->
                    RemoteImage(
                        url = url,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 280.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 5.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.shapes.medium
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp)
            ) {
                InfoRow(
                    label = AppEnv.getString("control_info_author"),
                    value = detail.author
                )
                HorizontalDivider(color = Color.Gray)
                InfoRow(
                    label = AppEnv.getString("control_info_version"),
                    value = detail.latestVersionName
                )
                HorizontalDivider(color = Color.Gray)
                InfoRow(
                    label = AppEnv.getString("control_info_device"),
                    value = detail.deviceText
                )
                HorizontalDivider(color = Color.Gray)
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Text(
                        text = AppEnv.getString("control_info_description"),
                        fontSize = 12.sp
                    )
                    Text(
                        text = detail.description,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { controller.openHistory() },
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = AppEnv.getString("control_download_history"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = { controller.downloadLatest() },
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = AppEnv.getString("control_download_latest"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.sp
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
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
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
        },
        update = { imageView ->
            Glide.with(imageView)
                .load(url)
                .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.NONE)
                .into(imageView)
        },
        modifier = modifier
    )
}

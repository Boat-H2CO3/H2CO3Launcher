package org.koishi.launcher.h2co3.ui.download

import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImagePainter
import org.koishi.launcher.h2co3.compose.H2CO3AsyncImage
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.mod.RemoteMod

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemoteModInfoScreen(controller: RemoteModInfoController) {
    LaunchedEffect(controller) {
        controller.loadAll()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        when {
            controller.loading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center)
            )

            controller.failed -> Column(
                modifier = Modifier.align(Alignment.Center).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                IconButton(
                    onClick = controller::reloadVersions,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.feature_download_ic_refresh),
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

            else -> Column(modifier = Modifier.fillMaxSize()) {
                AddonHeader(controller)
                Spacer(modifier = Modifier.height(10.dp))
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) {
                    if (maxWidth >= 560.dp) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ScreenshotPanel(
                                controller = controller,
                                modifier = Modifier
                                    .weight(0.5f)
                                    .fillMaxHeight()
                            )
                            VersionPanel(
                                controller = controller,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ScreenshotPanel(
                                controller = controller,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 160.dp)
                            )
                            VersionPanel(
                                controller = controller,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonHeader(controller: RemoteModInfoController) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            H2CO3AsyncImage(
                model = controller.iconUrl,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = controller.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (controller.tag.isNotBlank()) {
                        Text(
                            text = controller.tag,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = controller.description,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (controller.showMcmod) {
                    TextButton(
                        onClick = controller::openMcmod,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(text = AppEnv.getString("mcmod"), textAlign = TextAlign.Center)
                    }
                }
                if (controller.canOpenWebsite) {
                    IconButton(
                        onClick = controller::openWebsite,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.feature_download_ic_open),
                            contentDescription = null
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenshotPanel(
    controller: RemoteModInfoController,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            when {
                controller.screenshotsLoading -> CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center)
                )

                controller.screenshotsFailed -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    IconButton(
                        onClick = controller::reloadScreenshots,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.feature_download_ic_refresh),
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

                controller.screenshotsEmpty -> Text(
                    text = AppEnv.getString("mods_screenshot_no_result"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(8.dp)
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        controller.screenshots,
                        key = { index, screenshot -> "${screenshot.imageUrl}|$index" }
                    ) { _, screenshot ->
                        ScreenshotCard(screenshot = screenshot)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenshotCard(screenshot: RemoteMod.Screenshot) {
    var retryKey by remember(screenshot) { mutableStateOf(0) }
    var loading by remember(screenshot, retryKey) { mutableStateOf(true) }
    var failed by remember(screenshot, retryKey) { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                contentAlignment = Alignment.Center
            ) {
                H2CO3AsyncImage(
                    model = screenshot.imageUrl,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    retryKey = retryKey,
                    onState = { state ->
                        when (state) {
                            is AsyncImagePainter.State.Loading -> {
                                loading = true
                                failed = false
                            }
                            is AsyncImagePainter.State.Success -> {
                                loading = false
                                failed = false
                            }
                            is AsyncImagePainter.State.Error -> {
                                loading = false
                                failed = true
                            }
                            else -> Unit
                        }
                    }
                )
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
                if (failed) {
                    IconButton(
                        onClick = { retryKey++ },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.feature_download_ic_refresh),
                            contentDescription = AppEnv.getString("action_refresh")
                        )
                    }
                }
            }
            if (!screenshot.title.isNullOrBlank()) {
                Text(
                    text = screenshot.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3
                )
            }
            if (!screenshot.description.isNullOrBlank()) {
                Text(
                    text = screenshot.description,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4
                )
            }
        }
    }
}

@Composable
private fun VersionPanel(
    controller: RemoteModInfoController,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            OutlinedTextField(
                value = controller.filter,
                onValueChange = controller::updateFilter,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(text = AppEnv.getString("search")) }
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                items(controller.gameVersions, key = { it.version }) { item ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { controller.selectGameVersion(item.version) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = item.label,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

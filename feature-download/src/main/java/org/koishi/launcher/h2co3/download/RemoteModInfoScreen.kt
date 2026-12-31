package org.koishi.launcher.h2co3.download

import android.graphics.drawable.Drawable
import android.widget.ImageView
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import org.koishi.launcher.h2co3.feature.download.R
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.mod.RemoteMod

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

            controller.failed -> IconButton(
                onClick = controller::reloadVersions,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Icon(
                    painter = painterResource(R.drawable.feature_download_ic_refresh),
                    contentDescription = null
                )
            }

            else -> Column(modifier = Modifier.fillMaxSize()) {
                AddonHeader(controller)
                Spacer(modifier = Modifier.height(10.dp))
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
            }
        }
    }
}

@Composable
private fun AddonHeader(controller: RemoteModInfoController) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AndroidView(
                modifier = Modifier.size(30.dp),
                factory = { context ->
                    ImageView(context).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                },
                update = { imageView ->
                    Glide.with(imageView).load(controller.iconUrl).into(imageView)
                }
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = controller.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (controller.tag.isNotBlank()) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = controller.tag,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = controller.description,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (controller.showMcmod) {
                TextButton(onClick = controller::openMcmod) {
                    Text(text = AppEnv.getString("mcmod"))
                }
            }
            if (controller.canOpenWebsite) {
                IconButton(onClick = controller::openWebsite) {
                    Icon(
                        painter = painterResource(R.drawable.feature_download_ic_open),
                        contentDescription = null
                    )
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

                controller.screenshotsFailed -> IconButton(
                    onClick = controller::reloadScreenshots,
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.feature_download_ic_refresh),
                        contentDescription = null
                    )
                }

                controller.screenshotsEmpty -> Text(
                    text = AppEnv.getString("mods_screenshot_no_result"),
                    modifier = Modifier.align(Alignment.Center)
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(controller.screenshots) { screenshot ->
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
                    .height(150.dp),
                contentAlignment = Alignment.Center
            ) {
                key(screenshot.imageUrl, retryKey) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            ImageView(context).apply {
                                scaleType = ImageView.ScaleType.FIT_CENTER
                            }
                        },
                        update = { imageView ->
                            val requestKey = screenshot.imageUrl + "#" + retryKey
                            if (imageView.tag != requestKey) {
                                imageView.tag = requestKey
                                Glide.with(imageView)
                                    .load(screenshot.imageUrl)
                                    .diskCacheStrategy(DiskCacheStrategy.NONE)
                                    .fitCenter()
                                    .listener(object : RequestListener<Drawable> {
                                        override fun onLoadFailed(
                                            e: GlideException?,
                                            model: Any?,
                                            target: Target<Drawable>,
                                            isFirstResource: Boolean
                                        ): Boolean {
                                            imageView.post {
                                                loading = false
                                                failed = true
                                            }
                                            return false
                                        }

                                        override fun onResourceReady(
                                            resource: Drawable,
                                            model: Any,
                                            target: Target<Drawable>,
                                            dataSource: DataSource,
                                            isFirstResource: Boolean
                                        ): Boolean {
                                            imageView.post {
                                                loading = false
                                                failed = false
                                            }
                                            return false
                                        }
                                    })
                                    .into(imageView)
                            }
                        },
                        onRelease = { imageView ->
                            Glide.with(imageView).clear(imageView)
                        }
                    )
                }
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
                if (failed) {
                    IconButton(onClick = { retryKey++ }) {
                        Icon(
                            painter = painterResource(R.drawable.feature_download_ic_refresh),
                            contentDescription = null
                        )
                    }
                }
            }
            if (!screenshot.title.isNullOrBlank()) {
                Text(
                    text = screenshot.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!screenshot.description.isNullOrBlank()) {
                Text(
                    text = screenshot.description,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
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
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(controller.gameVersions, key = { it.version }) { item ->
                    Text(
                        text = item.label,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { controller.selectGameVersion(item.version) }
                            .padding(horizontal = 10.dp, vertical = 12.dp)
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

package org.koishi.launcher.h2co3.version

import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.koishi.launcher.h2co3.compose.observeAsState
import org.koishi.launcher.h2co3.feature.version.R
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun VersionSelectionScreen(
    controller: VersionSelectionController,
    modifier: Modifier = Modifier
) {
    val selectedProfile by Profiles.selectedProfileProperty().observeAsState()
    val selectedVersion by Profiles.selectedVersionProperty().observeAsState()

    LaunchedEffect(selectedProfile) {
        controller.onSelectedProfileChanged(selectedProfile)
    }
    LaunchedEffect(selectedVersion) {
        controller.onSelectedVersionChanged(selectedVersion)
    }

    Column(
        modifier = modifier
            .width(600.dp)
            .heightIn(min = 420.dp, max = 560.dp)
            .padding(16.dp)
    ) {
        Text(
            text = AppEnv.getString("version"),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
            Column(modifier = Modifier.weight(0.32f).fillMaxHeight()) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(controller.profiles, key = { it.profile.name }) { row ->
                        ProfileItem(controller, row)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { controller.refresh() },
                    enabled = !controller.loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(AppEnv.getString("action_refresh"))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { controller.addProfile() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(AppEnv.getString("version_new_profile"))
                }
            }
            Box(modifier = Modifier.weight(0.68f).fillMaxHeight().padding(start = 10.dp)) {
                if (controller.loading) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            controller.versions,
                            key = { "${it.profile.name}:${it.version}" }
                        ) { row ->
                            VersionItem(controller, row)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileItem(
    controller: VersionSelectionController,
    row: ProfileRow
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { controller.selectProfile(row.profile) },
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = if (row.selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = row.path,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { controller.deleteProfile(row.profile) }) {
                Icon(
                    painter = painterResource(R.drawable.feature_version_ic_delete),
                    contentDescription = null
                )
            }
        }
    }
}

@Composable
private fun VersionItem(
    controller: VersionSelectionController,
    row: VersionRow
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { controller.selectVersion(row) },
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = if (row.selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AndroidView(
                factory = { context ->
                    ImageView(context).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                },
                update = { imageView -> imageView.setImageDrawable(row.icon) },
                modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.version,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!row.tag.isNullOrEmpty()) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = row.tag,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                val subtitle = if (row.modCount != null) {
                    "${row.libraries}  Mods:${row.modCount}"
                } else {
                    row.libraries
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { controller.deleteVersion(row) }) {
                Icon(
                    painter = painterResource(R.drawable.feature_version_ic_delete),
                    contentDescription = null
                )
            }
        }
    }
}

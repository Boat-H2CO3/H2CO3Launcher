package org.koishi.launcher.h2co3.ui.version

import org.koishi.launcher.h2co3.compose.H2CO3AsyncImage
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.compose.observeAsStateWithLifecycle
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun VersionSelectionScreen(
    controller: VersionSelectionController,
    modifier: Modifier = Modifier
) {
    val selectedProfile by Profiles.selectedProfileProperty().observeAsStateWithLifecycle()
    val selectedVersion by Profiles.selectedVersionProperty().observeAsStateWithLifecycle()

    LaunchedEffect(selectedProfile) {
        controller.onSelectedProfileChanged(selectedProfile)
    }
    LaunchedEffect(selectedVersion) {
        controller.onSelectedVersionChanged(selectedVersion)
    }

    Column(
        modifier = modifier
            .widthIn(min = 280.dp, max = 680.dp)
            .fillMaxWidth()
            .heightIn(min = 300.dp, max = 560.dp)
            .padding(16.dp)
    ) {
        Text(
            text = AppEnv.getString("version"),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val wideLayout = maxWidth >= 560.dp
            val profileList: @Composable (Modifier) -> Unit = { mod ->
                LazyColumn(
                    modifier = mod,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(controller.profiles, key = { it.profile.name }) { row ->
                        ProfileItem(controller, row)
                    }
                }
            }
            val versionPane: @Composable (Modifier) -> Unit = { mod ->
                Box(modifier = mod, contentAlignment = Alignment.Center) {
                    if (controller.loading) {
                        CircularProgressIndicator()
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

            if (wideLayout) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(0.38f)) {
                        profileList(Modifier.fillMaxWidth().weight(1f))
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { controller.refresh() },
                            enabled = !controller.loading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = AppEnv.getString("action_refresh"),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { controller.addProfile() },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = AppEnv.getString("version_new_profile"),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                    versionPane(Modifier.weight(0.62f).fillMaxSize())
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    profileList(Modifier.fillMaxWidth().heightIn(max = 140.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { controller.refresh() },
                            enabled = !controller.loading,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(AppEnv.getString("action_refresh"), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                        OutlinedButton(
                            onClick = { controller.addProfile() },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(AppEnv.getString("version_new_profile"), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                    versionPane(Modifier.fillMaxWidth().weight(1f))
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
                .heightIn(min = 56.dp)
                .padding(start = 10.dp, top = 6.dp, end = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = row.path,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { controller.deleteProfile(row.profile) }) {
                Icon(
                    painter = painterResource(R.drawable.feature_version_ic_delete),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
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
                .heightIn(min = 56.dp)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            H2CO3AsyncImage(
                model = row.icon,
                modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.version,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!row.tag.isNullOrEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = row.tag,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { controller.deleteVersion(row) }) {
                Icon(
                    painter = painterResource(R.drawable.feature_version_ic_delete),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

package org.koishi.launcher.h2co3.download

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.feature.download.R
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun GameInstallerScreen(
    controller: GameInstallerController,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = AppEnv.getString("archive_name"),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.width(10.dp))
                OutlinedTextField(
                    value = controller.versionName,
                    onValueChange = { controller.updateVersionName(it) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 14.sp),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(10.dp))
                IconButton(onClick = { controller.install() }) {
                    Icon(
                        painter = painterResource(R.drawable.feature_download_ic_install),
                        contentDescription = null
                    )
                }
            }
        }
        Spacer(Modifier.size(10.dp))
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(controller.rows, key = { it.libraryId }) { row ->
                GameInstallerRowView(controller, row)
                Spacer(Modifier.size(10.dp))
            }
        }
    }
}

@Composable
private fun GameInstallerRowView(
    controller: GameInstallerController,
    row: GameInstallerRow
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = row.selectable) { controller.selectLibrary(row.libraryId) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(row.iconRes),
                contentDescription = null,
                modifier = Modifier.size(30.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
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
                IconButton(onClick = { controller.removeLibrary(row.libraryId) }) {
                    Icon(
                        painter = painterResource(R.drawable.feature_download_ic_close),
                        contentDescription = null
                    )
                }
            }
            if (row.selectable) {
                IconButton(onClick = { controller.selectLibrary(row.libraryId) }) {
                    Icon(
                        painter = painterResource(R.drawable.feature_download_ic_arrow_forward),
                        contentDescription = null
                    )
                }
            }
        }
    }
}

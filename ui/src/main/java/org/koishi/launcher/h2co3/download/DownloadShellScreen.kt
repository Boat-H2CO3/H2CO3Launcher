package org.koishi.launcher.h2co3.download

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.koishi.launcher.h2co3.util.AppEnv

private val tabTitles = listOf(
    "version_game",
    "modpack",
    "mods",
    "resourcepack",
    "world",
    "shaderpack"
)

@Composable
fun DownloadShellScreen(
    controller: DownloadShellController,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ScrollableTabRow(
            selectedTabIndex = controller.selectedIndex,
            edgePadding = 10.dp,
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ) {
            tabTitles.forEachIndexed { index, key ->
                Tab(
                    selected = controller.selectedIndex == index,
                    onClick = { controller.selectTab(index) },
                    text = {
                        Text(
                            text = AppEnv.getString(key),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
                .padding(top = 0.dp)
        ) {
            content()
        }
    }
}

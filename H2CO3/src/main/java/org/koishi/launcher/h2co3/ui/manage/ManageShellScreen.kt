package org.koishi.launcher.h2co3.ui.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.koishi.launcher.h2co3.util.AppEnv

private val tabTitles = listOf(
    "manage",
    "settings_game",
    "settings_tabs_installers",
    "mods_manage",
    "world_manage"
)

@Composable
fun ManageShellScreen(
    controller: ManageShellController,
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
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            content()
        }
    }
}

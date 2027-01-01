package org.koishi.launcher.h2co3.main

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import org.koishi.launcher.h2co3.compose.event.H2EventHost
import org.koishi.launcher.h2co3library.R

enum class MainShellTab {
    HOME,
    MANAGE,
    DOWNLOAD,
    CONTROLLER,
    SETTING
}

/**
 * Localized labels supplied by the application shell so the feature module
 * keeps its own resource namespace while following the app locale.
 */
data class MainShellLabels(
    val home: String,
    val manage: String,
    val download: String,
    val controller: String,
    val setting: String
) {
    fun title(tab: MainShellTab): String = when (tab) {
        MainShellTab.HOME -> home
        MainShellTab.MANAGE -> manage
        MainShellTab.DOWNLOAD -> download
        MainShellTab.CONTROLLER -> controller
        MainShellTab.SETTING -> setting
    }
}

@DrawableRes
private fun MainShellTab.iconRes(): Int = when (this) {
    MainShellTab.HOME -> R.drawable.feature_main_ic_nav_home
    MainShellTab.MANAGE -> R.drawable.feature_main_ic_nav_manage
    MainShellTab.DOWNLOAD -> R.drawable.feature_main_ic_nav_download
    MainShellTab.CONTROLLER -> R.drawable.feature_main_ic_nav_controller
    MainShellTab.SETTING -> R.drawable.feature_main_ic_nav_setting
}

/**
 * Compose shell for the launcher: full-height navigation rail on the left and
 * a top bar with home/settings actions above the active tab content. Hosts the
 * composition-tree dialog/snackbar event overlay above the shell content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShellScreen(
    title: String,
    selectedTab: MainShellTab?,
    labels: MainShellLabels,
    onTabSelected: (MainShellTab) -> Unit,
    onBack: () -> Unit,
    onHomeAction: () -> Unit,
    onSettingsAction: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier.fillMaxSize()
        ) {
            NavigationRail(
                modifier = Modifier.fillMaxHeight(),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                MainShellTab.entries.forEach { tab ->
                    NavigationRailItem(
                        selected = selectedTab == tab,
                        onClick = { onTabSelected(tab) },
                        icon = {
                            Icon(
                                painter = painterResource(tab.iconRes()),
                                contentDescription = labels.title(tab)
                            )
                        },
                        label = {
                            Text(
                                text = labels.title(tab),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
                Spacer(Modifier.weight(1f))
                NavigationRailItem(
                    selected = false,
                    onClick = onBack,
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.feature_main_ic_nav_back),
                            contentDescription = null
                        )
                    }
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                TopAppBar(
                    title = {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent
                    ),
                    actions = {
                        IconButton(onClick = onHomeAction) {
                            Icon(
                                painter = painterResource(R.drawable.feature_main_ic_nav_home),
                                contentDescription = labels.home
                            )
                        }
                        IconButton(onClick = onSettingsAction) {
                            Icon(
                                painter = painterResource(R.drawable.feature_main_ic_action_settings),
                                contentDescription = labels.setting
                            )
                        }
                    }
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    content()
                }
            }
        }
        H2EventHost()
    }
}

package org.koishi.launcher.h2co3.main

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import org.koishi.launcher.h2co3.compose.event.H2EventHost
import org.koishi.launcher.h2co3.ui.R

enum class MainShellTab {
    HOME,
    MANAGE,
    DOWNLOAD,
    CONTROLLER,
    SETTING
}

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
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(min = 72.dp, max = 104.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                windowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Start + WindowInsetsSides.Top + WindowInsetsSides.Bottom
                )
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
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
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }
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
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top),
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
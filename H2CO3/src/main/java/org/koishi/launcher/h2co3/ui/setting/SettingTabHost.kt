package org.koishi.launcher.h2co3.ui.setting

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.navigation.NavHostController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.serialization.Serializable
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.ui.setting.AboutController
import org.koishi.launcher.h2co3.ui.setting.AboutHost
import org.koishi.launcher.h2co3.ui.setting.AboutScreen
import org.koishi.launcher.h2co3.ui.setting.CommunityController
import org.koishi.launcher.h2co3.ui.setting.CommunityHost
import org.koishi.launcher.h2co3.ui.setting.CommunityScreen
import org.koishi.launcher.h2co3.ui.setting.HelpController
import org.koishi.launcher.h2co3.ui.setting.HelpHost
import org.koishi.launcher.h2co3.ui.setting.HelpScreen
import org.koishi.launcher.h2co3.ui.setting.LauncherSettingsScreen
import org.koishi.launcher.h2co3.ui.setting.SettingShellController
import org.koishi.launcher.h2co3.ui.setting.SettingShellScreen
import org.koishi.launcher.h2co3.ui.setting.VersionSettingsScreen
import org.koishi.launcher.h2co3.ui.manage.createVersionSettingsController

private const val PAGE_ID_SETTING_GAME = 15030

@Serializable
sealed interface SettingTabRoute {
    @Serializable
    data object Game : SettingTabRoute

    @Serializable
    data object Launcher : SettingTabRoute

    @Serializable
    data object Help : SettingTabRoute

    @Serializable
    data object Community : SettingTabRoute

    @Serializable
    data object About : SettingTabRoute
}

/**
 * Compose settings tab backed by a nested Navigation Compose NavHost for its
 * five top-level tabs.
 */
class SettingTabHost(
    private val context: Context
) {
    private var navController: NavHostController? = null

    val shellController = SettingShellController { index -> onTabSelected(index) }
    val versionSettingsController =
        createVersionSettingsController(context, PAGE_ID_SETTING_GAME, true)

    private val helpController = HelpController(
        context,
        object : HelpHost {
            override fun openLink(url: String) {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    )

    private val communityController = CommunityController(
        object : CommunityHost {
            override fun openDiscord() {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DISCORD_URL)))
            }

            override fun joinQQGroup() {
                val intent = Intent().setData(
                    Uri.parse(
                        "mqqopensdkapi://bizAgent/qm/qr?url=http%3A%2F%2Fqm.qq.com%2Fcgi-bin%2Fqm%2Fqr%3Ffrom%3Dapp%26p%3Dandroid%26jump_from%3Dwebapi%26k%3D" +
                            QQ_GROUP_KEY
                    )
                )
                try {
                    context.startActivity(intent)
                } catch (_: Exception) {
                    // Keep parity with the legacy page: ignore failures when QQ is unavailable.
                }
            }
        }
    )

    private val aboutController = AboutController(
        object : AboutHost {
            override fun openLink(url: String) {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    )

    fun loadSelectedVersion() {
        versionSettingsController.loadVersion(Profiles.getSelectedProfile(), null)
    }

    fun onTabSelected(index: Int) {
        val route: SettingTabRoute = when (index) {
            1 -> SettingTabRoute.Launcher
            2 -> SettingTabRoute.Help
            3 -> SettingTabRoute.Community
            4 -> SettingTabRoute.About
            else -> SettingTabRoute.Game
        }
        navController?.let { nav ->
            nav.navigate(route) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
        if (index == 0) {
            loadSelectedVersion()
        }
    }

    fun onStart() {
        loadSelectedVersion()
    }

    fun onResume() {
        versionSettingsController.onResume()
    }

    fun onDestroy() {
        versionSettingsController.dispose()
        navController = null
    }

    @Composable
    fun Content() {
        val nav = rememberNavController()
        DisposableEffect(nav) {
            navController = nav
            onDispose {
                if (navController === nav) {
                    navController = null
                }
            }
        }
        val backStackEntry by nav.currentBackStackEntryAsState()
        val currentIndex = SettingTabHost.settingTabIndexForRoute(backStackEntry?.destination?.route)
        LaunchedEffect(currentIndex) {
            shellController.syncSelection(currentIndex)
        }
        SettingShellScreen(controller = shellController) {
            NavHost(
                navController = nav,
                startDestination = SettingTabRoute.Game
            ) {
                composable<SettingTabRoute.Game> {
                    VersionSettingsScreen(controller = versionSettingsController)
                }
                composable<SettingTabRoute.Launcher> {
                    LauncherSettingsScreen(activity = context as Activity)
                }
                composable<SettingTabRoute.Help> {
                    HelpScreen(controller = helpController)
                }
                composable<SettingTabRoute.Community> {
                    CommunityScreen(controller = communityController)
                }
                composable<SettingTabRoute.About> {
                    AboutScreen(controller = aboutController)
                }
            }
        }
    }

    companion object {
        const val DISCORD_URL = "https://discord.gg/ffhvuXTwyV"
        const val QQ_GROUP_KEY = "9_Mnxe5x1l6L7giLuRYQyBh0iWBgCUbw"

        @JvmStatic
        fun settingTabIndexForRoute(routeName: String?): Int = when (routeName) {
            SettingTabRoute.Launcher::class.qualifiedName -> 1
            SettingTabRoute.Help::class.qualifiedName -> 2
            SettingTabRoute.Community::class.qualifiedName -> 3
            SettingTabRoute.About::class.qualifiedName -> 4
            else -> 0
        }
    }
}
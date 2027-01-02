package org.koishi.launcher.h2co3.navigation

import kotlinx.serialization.Serializable
import org.koishi.launcher.h2co3.ui.main.MainShellTab

/**
 * Type-safe top-level destinations for the launcher shell NavHost.
 */
@Serializable
sealed interface LauncherRoute {

    @Serializable
    data object Home : LauncherRoute

    @Serializable
    data object Manage : LauncherRoute

    @Serializable
    data object Download : LauncherRoute

    @Serializable
    data object Controller : LauncherRoute

    @Serializable
    data object Setting : LauncherRoute
}

fun LauncherRoute.toMainShellTab(): MainShellTab = when (this) {
    LauncherRoute.Home -> MainShellTab.HOME
    LauncherRoute.Manage -> MainShellTab.MANAGE
    LauncherRoute.Download -> MainShellTab.DOWNLOAD
    LauncherRoute.Controller -> MainShellTab.CONTROLLER
    LauncherRoute.Setting -> MainShellTab.SETTING
}

fun MainShellTab.toLauncherRoute(): LauncherRoute = when (this) {
    MainShellTab.HOME -> LauncherRoute.Home
    MainShellTab.MANAGE -> LauncherRoute.Manage
    MainShellTab.DOWNLOAD -> LauncherRoute.Download
    MainShellTab.CONTROLLER -> LauncherRoute.Controller
    MainShellTab.SETTING -> LauncherRoute.Setting
}

/**
 * Resolves the current top-level tab from a NavDestination route name without
 * polymorphic deserialization pitfalls.
 */
fun resolveMainShellTab(routeName: String?): MainShellTab? {
    if (routeName == null) return null
    return when {
        routeName == LauncherRoute.Home::class.qualifiedName -> MainShellTab.HOME
        routeName == LauncherRoute.Manage::class.qualifiedName -> MainShellTab.MANAGE
        routeName == LauncherRoute.Download::class.qualifiedName -> MainShellTab.DOWNLOAD
        routeName == LauncherRoute.Controller::class.qualifiedName -> MainShellTab.CONTROLLER
        routeName == LauncherRoute.Setting::class.qualifiedName -> MainShellTab.SETTING
        else -> null
    }
}

package org.koishi.launcher.h2co3.navigation

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import org.koishi.launcher.h2co3.ui.main.MainShellTab
import org.koishi.launcher.h2co3core.auth.Account

/**
 * Callbacks implemented by the home tab host so account dialogs can refresh the
 * home page without holding a static singleton reference to MainTabHost.
 */
interface HomeActions {
    fun refreshHome()
    fun refreshProfile()
    fun refreshAvatar(account: Account)
}

/**
 * Facade over the launcher NavController for non-composable callers (legacy
 * Java/Kotlin hosts, tasks and dialogs). Safe to call before NavHost attaches.
 */
class LauncherNavigator {

    private val _currentTab = mutableStateOf<MainShellTab?>(MainShellTab.HOME)
    val currentTab: State<MainShellTab?> = _currentTab

    @Volatile
    private var controller: NavController? = null

    @Volatile
    var homeActions: HomeActions? = null

    fun attach(controller: NavController) {
        this.controller = controller
    }

    fun detach(controller: NavController) {
        if (this.controller === controller) {
            this.controller = null
        }
    }

    fun isAttached(): Boolean = controller != null

    fun updateCurrentTab(tab: MainShellTab?) {
        _currentTab.value = tab
    }

    fun navigateToTab(tab: MainShellTab) {
        navigateToRoute(tab.toLauncherRoute())
    }

    fun navigateToRoute(route: LauncherRoute) {
        val nav = controller ?: return
        val startDestination = nav.graph.findStartDestination()
        nav.navigate(route) {
            popUpTo(startDestination.id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    /**
     * Pops the top-level back stack back to HOME (without touching sub-tab
     * stacks if HOME is not on top). Used by domain roots when back navigation
     * must exit the current top-level tab.
     */
    fun popToHome(): Boolean {
        val nav = controller ?: return false
        return nav.popBackStack(LauncherRoute.Home, inclusive = false)
    }

    fun popBackStack(): Boolean = controller?.popBackStack() ?: false

    companion object {
        @JvmField
        val Default: LauncherNavigator = LauncherNavigator()
    }
}

val LocalLauncherNavigator = staticCompositionLocalOf<LauncherNavigator> { LauncherNavigator.Default }

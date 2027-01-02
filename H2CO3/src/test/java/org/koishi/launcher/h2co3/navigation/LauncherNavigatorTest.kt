package org.koishi.launcher.h2co3.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koishi.launcher.h2co3.ui.main.MainShellTab
import org.koishi.launcher.h2co3core.auth.Account

class LauncherNavigatorTest {

    @Test
    fun tabAndRouteRoundTripIsLossless() {
        MainShellTab.entries.forEach { tab ->
            assertEquals(tab, tab.toLauncherRoute().toMainShellTab())
        }
        assertEquals(5, MainShellTab.entries.size)
    }

    @Test
    fun routeNameResolutionMapsAllFiveTabsAndIgnoresUnknown() {
        assertEquals(MainShellTab.HOME, resolveMainShellTab(LauncherRoute.Home::class.qualifiedName))
        assertEquals(MainShellTab.MANAGE, resolveMainShellTab(LauncherRoute.Manage::class.qualifiedName))
        assertEquals(MainShellTab.DOWNLOAD, resolveMainShellTab(LauncherRoute.Download::class.qualifiedName))
        assertEquals(MainShellTab.CONTROLLER, resolveMainShellTab(LauncherRoute.Controller::class.qualifiedName))
        assertEquals(MainShellTab.SETTING, resolveMainShellTab(LauncherRoute.Setting::class.qualifiedName))
        assertNull(resolveMainShellTab(null))
        assertNull(resolveMainShellTab("unknown.route"))
    }

    @Test
    fun navigatorWithoutControllerIsSafeToCall() {
        val navigator = LauncherNavigator()
        assertFalse(navigator.isAttached())
        assertFalse(navigator.popBackStack())
        navigator.navigateToTab(MainShellTab.DOWNLOAD)
        assertEquals(MainShellTab.HOME, navigator.currentTab.value)

        navigator.updateCurrentTab(MainShellTab.SETTING)
        assertEquals(MainShellTab.SETTING, navigator.currentTab.value)
        navigator.updateCurrentTab(null)
        assertNull(navigator.currentTab.value)
    }

    @Test
    fun homeActionsBridgeDispatchesCallbacks() {
        val navigator = LauncherNavigator()
        val calls = mutableListOf<String>()
        val bridge = object : HomeActions {
            override fun refreshHome() {
                calls.add("refreshHome")
            }

            override fun refreshProfile() {
                calls.add("refreshProfile")
            }

            override fun refreshAvatar(account: Account) {
                calls.add("refreshAvatar")
            }
        }
        assertNull(navigator.homeActions)
        navigator.homeActions = bridge
        assertTrue(navigator.homeActions === bridge)

        navigator.homeActions?.refreshHome()
        navigator.homeActions?.refreshProfile()
        assertEquals(listOf("refreshHome", "refreshProfile"), calls)
    }
}

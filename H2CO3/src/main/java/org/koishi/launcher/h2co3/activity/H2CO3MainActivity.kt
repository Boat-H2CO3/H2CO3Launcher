package org.koishi.launcher.h2co3.activity

import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.ui.main.MainShellLabels
import org.koishi.launcher.h2co3.ui.main.MainShellScreen
import org.koishi.launcher.h2co3.ui.main.MainShellTab
import org.koishi.launcher.h2co3.navigation.LauncherNavigator
import org.koishi.launcher.h2co3.navigation.LauncherRoute
import org.koishi.launcher.h2co3.navigation.resolveMainShellTab
import org.koishi.launcher.h2co3.setting.ConfigHolder
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.controller.ControllerTabHost
import org.koishi.launcher.h2co3.ui.download.DownloadTabHost
import org.koishi.launcher.h2co3.ui.main.MainTabHost
import org.koishi.launcher.h2co3.ui.manage.ManageTabHost
import org.koishi.launcher.h2co3.ui.setting.SettingTabHost
import org.koishi.launcher.h2co3.upgrade.UpdateChecker
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3.component.BaseActivity
import java.io.IOException
import java.lang.ref.WeakReference
import java.util.logging.Level

/**
 * Single Compose shell for the launcher backed by Navigation Compose.
 * Top-level 5 tabs each keep their back-stack state via saveState/restoreState;
 * inner temporary route stacks remain owned by each domain host during P2A.
 */
class H2CO3MainActivity : BaseActivity() {

    companion object {
        private var instance: WeakReference<H2CO3MainActivity>? = null

        @JvmStatic
        fun getInstance(): H2CO3MainActivity =
            instance?.get() ?: error("H2CO3MainActivity is not initialized")
    }

    lateinit var mainTabHost: MainTabHost
        private set

    private lateinit var navController: NavHostController

    private val manageTabDelegate = lazy { ManageTabHost(this) }
    private val downloadTabDelegate = lazy { DownloadTabHost(this) }
    private val controllerTabDelegate = lazy { ControllerTabHost(this) }
    private val settingTabDelegate = lazy { SettingTabHost(this) }

    private val manageTabHost: ManageTabHost by manageTabDelegate
    private val downloadTabHost: DownloadTabHost by downloadTabDelegate
    private val controllerTabHost: ControllerTabHost by controllerTabDelegate
    private val settingTabHost: SettingTabHost by settingTabDelegate

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        instance = WeakReference(this)
        showMessageListView()

        try {
            ConfigHolder.init()
        } catch (e: IOException) {
            Logging.LOG.log(Level.WARNING, e.message)
        }

        mainTabHost = MainTabHost(this)
        val composeView = ComposePage.createView(this) {
            val controller = rememberNavController()
            navController = controller

            DisposableEffect(controller) {
                LauncherNavigator.Default.attach(controller)
                onDispose { LauncherNavigator.Default.detach(controller) }
            }

            val backStackEntry by controller.currentBackStackEntryAsState()
            val currentTab: MainShellTab =
                resolveMainShellTab(backStackEntry?.destination?.route) ?: MainShellTab.HOME

            LaunchedEffect(currentTab) {
                LauncherNavigator.Default.updateCurrentTab(currentTab)
            }

            val labels = MainShellLabels(
                home = stringResource(R.string.app_name),
                manage = stringResource(R.string.manage),
                download = stringResource(R.string.download),
                controller = stringResource(R.string.controller),
                setting = stringResource(R.string.setting)
            )
            val title = when (currentTab) {
                MainShellTab.HOME -> labels.home
                MainShellTab.MANAGE -> labels.manage
                MainShellTab.DOWNLOAD -> labels.download
                MainShellTab.CONTROLLER -> labels.controller
                MainShellTab.SETTING -> labels.setting
            }

            MainShellScreen(
                title = title,
                selectedTab = currentTab,
                labels = labels,
                onTabSelected = { onTabSelected(it) },
                onBack = { onBackPressedFromShell() },
                onHomeAction = { selectHome() },
                onSettingsAction = { onTabSelected(MainShellTab.SETTING) }
            ) {
                NavHost(
                    navController = controller,
                    startDestination = LauncherRoute.Home
                ) {
                    composable<LauncherRoute.Home> {
                        LaunchedEffect(Unit) { mainTabHost.onStart() }
                        mainTabHost.Content()
                    }
                    composable<LauncherRoute.Manage> {
                        LaunchedEffect(Unit) { manageTabHost.onStart() }
                        manageTabHost.Content()
                    }
                    composable<LauncherRoute.Download> {
                        downloadTabHost.Content()
                    }
                    composable<LauncherRoute.Controller> {
                        controllerTabHost.Content()
                    }
                    composable<LauncherRoute.Setting> {
                        LaunchedEffect(Unit) { settingTabHost.onStart() }
                        settingTabHost.Content()
                    }
                }
            }
        }
        setContentView(composeView)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                onBackPressedFromShell()
            }
        })
        UpdateChecker.getInstance().checkAuto(this).start()
    }

    private fun currentMainTab(): MainShellTab {
        if (!::navController.isInitialized) return MainShellTab.HOME
        return resolveMainShellTab(navController.currentBackStackEntry?.destination?.route)
            ?: MainShellTab.HOME
    }

    private fun onTabSelected(tab: MainShellTab) {
        if (!::mainTabHost.isInitialized || !::navController.isInitialized) return
        if (currentMainTab() == tab) return

        when (tab) {
            MainShellTab.MANAGE -> {
                val selectedProfile = Profiles.getSelectedProfile()
                val version = selectedProfile?.selectedVersion
                if (version == null) {
                    // Preserve shell contract: MANAGE without selected version lands on DOWNLOAD.
                    LauncherNavigator.Default.navigateToTab(MainShellTab.DOWNLOAD)
                } else {
                    manageTabHost.setVersion(version, selectedProfile)
                    LauncherNavigator.Default.navigateToTab(MainShellTab.MANAGE)
                }
            }

            else -> LauncherNavigator.Default.navigateToTab(tab)
        }
    }

    private fun selectHome() {
        if (!::mainTabHost.isInitialized) return
        LauncherNavigator.Default.navigateToTab(MainShellTab.HOME)
    }

    private fun onBackPressedFromShell() {
        if (!::mainTabHost.isInitialized || !::navController.isInitialized) return
        val handled = when (currentMainTab()) {
            MainShellTab.MANAGE -> manageTabHost.onBackPressed()
            MainShellTab.DOWNLOAD -> downloadTabHost.onBackPressed()
            else -> false
        }
        if (handled) return

        // Top-level back stack pops back to startDestination (HOME) when not on HOME.
        if (LauncherNavigator.Default.popBackStack()) {
            return
        }

        // At root HOME: return to system launcher and keep process alive for background tasks.
        val intent = Intent(Intent.ACTION_MAIN)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        intent.addCategory(Intent.CATEGORY_HOME)
        startActivity(intent)
        moveTaskToBack(true)
    }

    override fun onResume() {
        super.onResume()
        if (manageTabDelegate.isInitialized()) {
            manageTabHost.onResume()
        }
        if (settingTabDelegate.isInitialized()) {
            settingTabHost.onResume()
        }
    }

    override fun onDestroy() {
        if (::mainTabHost.isInitialized) {
            mainTabHost.onDestroy()
        }
        if (manageTabDelegate.isInitialized()) {
            manageTabHost.onDestroy()
        }
        if (downloadTabDelegate.isInitialized()) {
            downloadTabHost.onDestroy()
        }
        if (controllerTabDelegate.isInitialized()) {
            controllerTabHost.onDestroy()
        }
        if (settingTabDelegate.isInitialized()) {
            settingTabHost.onDestroy()
        }
        super.onDestroy()
    }
}
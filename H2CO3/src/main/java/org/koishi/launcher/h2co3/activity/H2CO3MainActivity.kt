package org.koishi.launcher.h2co3.activity

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.main.MainShellLabels
import org.koishi.launcher.h2co3.main.MainShellScreen
import org.koishi.launcher.h2co3.main.MainShellTab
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
import org.koishi.launcher.h2co3library.component.BaseActivity
import java.io.IOException
import java.lang.ref.WeakReference
import java.util.logging.Level

/**
 * Single Compose shell for the launcher. The navigation rail, top bar and all
 * five tabs are rendered in one Compose composition; each tab owns its own
 * Compose route stack and lifecycle.
 */
class H2CO3MainActivity : BaseActivity() {

    companion object {
        private var instance: WeakReference<H2CO3MainActivity>? = null

        @JvmStatic
        fun getInstance(): H2CO3MainActivity =
            instance?.get() ?: error("H2CO3MainActivity is not initialized")
    }

    lateinit var mainTabHost: MainTabHost

    private val manageTabDelegate = lazy { ManageTabHost(this) }
    private val downloadTabDelegate = lazy { DownloadTabHost(this) }
    private val controllerTabDelegate = lazy { ControllerTabHost(this) }
    private val settingTabDelegate = lazy { SettingTabHost(this) }

    private val manageTabHost: ManageTabHost by manageTabDelegate
    private val downloadTabHost: DownloadTabHost by downloadTabDelegate
    private val controllerTabHost: ControllerTabHost by controllerTabDelegate
    private val settingTabHost: SettingTabHost by settingTabDelegate

    private var selectedTab by mutableStateOf<MainShellTab?>(MainShellTab.HOME)
    private var activeTab by mutableStateOf(MainShellTab.HOME)
    private var menuItem: MainShellTab? = MainShellTab.HOME
    private var toolbarTitle by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        instance = WeakReference(this)
        toolbarTitle = getString(R.string.app_name)
        showMessageListView()

        try {
            ConfigHolder.init()
        } catch (e: IOException) {
            Logging.LOG.log(Level.WARNING, e.message)
        }

        mainTabHost = MainTabHost(this)
        val composeView = ComposePage.createView(this) {
            MainShellScreen(
                title = toolbarTitle,
                selectedTab = selectedTab,
                labels = MainShellLabels(
                    home = stringResource(R.string.app_name),
                    manage = stringResource(R.string.manage),
                    download = stringResource(R.string.download),
                    controller = stringResource(R.string.controller),
                    setting = stringResource(R.string.setting)
                ),
                onTabSelected = { onTabSelected(it) },
                onBack = { onBackPressedFromShell() },
                onHomeAction = { onHomeAction() },
                onSettingsAction = { onSettingsAction() }
            ) {
                when (activeTab) {
                    MainShellTab.HOME -> mainTabHost.Content()
                    MainShellTab.MANAGE -> manageTabHost.Content()
                    MainShellTab.DOWNLOAD -> downloadTabHost.Content()
                    MainShellTab.CONTROLLER -> controllerTabHost.Content()
                    MainShellTab.SETTING -> settingTabHost.Content()
                }
            }
        }
        setContentView(composeView)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                onBackPressedFromShell()
            }
        })
        mainTabHost.onStart()
        UpdateChecker.getInstance().checkAuto(this).start()
    }

    private fun switchToTab(tab: MainShellTab) {
        if (activeTab == tab) return
        activeTab = tab
        when (tab) {
            MainShellTab.HOME -> mainTabHost.onStart()
            MainShellTab.MANAGE -> manageTabHost.onStart()
            MainShellTab.DOWNLOAD -> Unit
            MainShellTab.CONTROLLER -> Unit
            MainShellTab.SETTING -> settingTabHost.onStart()
        }
    }

    private fun onTabSelected(tab: MainShellTab) {
        if (!::mainTabHost.isInitialized) return
        if (selectedTab == tab) return

        menuItem = tab
        selectedTab = tab
        when (tab) {
            MainShellTab.HOME -> {
                if (activeTab != MainShellTab.HOME) {
                    toolbarTitle = getString(R.string.app_name)
                    switchToTab(MainShellTab.HOME)
                }
            }

            MainShellTab.MANAGE -> {
                if (activeTab != MainShellTab.MANAGE) {
                    val selectedProfile = Profiles.getSelectedProfile()
                    val version = selectedProfile?.selectedVersion
                    if (version == null) {
                        toolbarTitle = getString(R.string.download)
                        switchToTab(MainShellTab.DOWNLOAD)
                        menuItem = MainShellTab.DOWNLOAD
                        selectedTab = MainShellTab.DOWNLOAD
                    } else {
                        toolbarTitle = getString(R.string.manage)
                        manageTabHost.setVersion(version, selectedProfile)
                        switchToTab(MainShellTab.MANAGE)
                    }
                }
            }

            MainShellTab.DOWNLOAD -> {
                if (activeTab != MainShellTab.DOWNLOAD) {
                    toolbarTitle = getString(R.string.download)
                    switchToTab(MainShellTab.DOWNLOAD)
                }
            }

            MainShellTab.CONTROLLER -> {
                if (activeTab != MainShellTab.CONTROLLER) {
                    toolbarTitle = getString(R.string.controller)
                    switchToTab(MainShellTab.CONTROLLER)
                }
            }

            MainShellTab.SETTING -> {
                if (activeTab != MainShellTab.SETTING) {
                    toolbarTitle = getString(R.string.setting)
                    switchToTab(MainShellTab.SETTING)
                }
            }
        }
    }

    private fun onBackPressedFromShell() {
        if (!::mainTabHost.isInitialized) return
        val handled = when (activeTab) {
            MainShellTab.MANAGE -> manageTabHost.onBackPressed()
            MainShellTab.DOWNLOAD -> downloadTabHost.onBackPressed()
            MainShellTab.CONTROLLER -> controllerTabHost.onBackPressed()
            else -> false
        }
        if (handled) return
        if (activeTab == MainShellTab.HOME) {
            val i = Intent(Intent.ACTION_MAIN)
            i.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            i.addCategory(Intent.CATEGORY_HOME)
            startActivity(i)
            System.exit(0)
        } else {
            menuItem = MainShellTab.HOME
            selectedTab = MainShellTab.HOME
            toolbarTitle = getString(R.string.app_name)
            switchToTab(MainShellTab.HOME)
        }
    }

    private fun onHomeAction() {
        if (!::mainTabHost.isInitialized) return
        if (activeTab != MainShellTab.HOME) {
            setNavigationItemChecked(MainShellTab.HOME)
            toolbarTitle = getString(R.string.app_name)
            switchToTab(MainShellTab.HOME)
            menuItem = MainShellTab.HOME
        }
    }

    private fun onSettingsAction() {
        if (!::mainTabHost.isInitialized) return
        if (activeTab != MainShellTab.SETTING) {
            setNavigationItemChecked(MainShellTab.SETTING)
            toolbarTitle = getString(R.string.setting)
            switchToTab(MainShellTab.SETTING)
            menuItem = MainShellTab.SETTING
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event != null && event.keyCode == KeyEvent.KEYCODE_BACK) {
            onBackPressedFromShell()
            return true
        }
        return super.onKeyDown(keyCode, event)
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
        if (settingTabDelegate.isInitialized()) {
            settingTabHost.onDestroy()
        }
        super.onDestroy()
    }

    fun showHomeFromManage() {
        if (!::mainTabHost.isInitialized) return
        menuItem = MainShellTab.HOME
        selectedTab = MainShellTab.HOME
        toolbarTitle = getString(R.string.app_name)
        switchToTab(MainShellTab.HOME)
    }

    fun setNavigationItemChecked(itemId: MainShellTab?) {
        selectedTab = itemId
    }

    fun cleanItemChecked() {
        menuItem = null
        setNavigationItemChecked(null)
    }
}

package org.koishi.launcher.h2co3.activity

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.main.MainShellLabels
import org.koishi.launcher.h2co3.main.MainShellScreen
import org.koishi.launcher.h2co3.main.MainShellTab
import org.koishi.launcher.h2co3.setting.ConfigHolder
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.UIManager
import org.koishi.launcher.h2co3.upgrade.UpdateChecker
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.IOException
import java.lang.ref.WeakReference
import java.util.logging.Level

/**
 * Compose shell around the legacy page container.
 *
 * The navigation rail and top bar are Compose UI; pages and temp pages still
 * live in [H2CO3LauncherUILayout] and are managed by [UIManager].
 */
class H2CO3MainActivity : BaseActivity() {

    companion object {
        private var instance: WeakReference<H2CO3MainActivity>? = null

        @JvmStatic
        fun getInstance(): H2CO3MainActivity =
            instance?.get() ?: error("H2CO3MainActivity is not initialized")
    }

    lateinit var uiManager: UIManager

    private var selectedTab by mutableStateOf<MainShellTab?>(MainShellTab.HOME)
    private var menuItem: MainShellTab? = MainShellTab.HOME
    private var toolbarTitle by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        instance = WeakReference(this)
        toolbarTitle = getString(R.string.app_name)

        val layout = H2CO3LauncherUILayout(this)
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
                AndroidView(
                    factory = { layout },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        setContentView(composeView)
        showMessageListView()

        try {
            ConfigHolder.init()
        } catch (e: IOException) {
            Logging.LOG.log(Level.WARNING, e.message)
        }

        layout.post {
            val manager = UIManager(this, layout)
            uiManager = manager
            manager.registerDefaultBackEvent {
                if (manager.currentUI === manager.mainUI) {
                    val i = Intent(Intent.ACTION_MAIN)
                    i.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    i.addCategory(Intent.CATEGORY_HOME)
                    startActivity(i)
                    System.exit(0)
                } else {
                    manager.switchUI(manager.mainUI)
                    setNavigationItemChecked(MainShellTab.HOME)
                }
            }
            manager.init {
                manager.switchUI(manager.mainUI)
                UpdateChecker.getInstance().checkAuto(this).start()
            }
        }
    }

    private fun onTabSelected(tab: MainShellTab) {
        if (!::uiManager.isInitialized) return
        if (selectedTab == tab) return

        menuItem = tab
        selectedTab = tab
        when (tab) {
            MainShellTab.HOME -> {
                if (uiManager.currentUI !== uiManager.mainUI) {
                    toolbarTitle = getString(R.string.app_name)
                    uiManager.switchUI(uiManager.mainUI)
                }
            }

            MainShellTab.MANAGE -> {
                if (uiManager.currentUI !== uiManager.manageUI) {
                    val selectedProfile = Profiles.getSelectedProfile()
                    val version = selectedProfile?.selectedVersion
                    if (version == null) {
                        toolbarTitle = getString(R.string.download)
                        uiManager.switchUI(uiManager.downloadUI)
                        menuItem = MainShellTab.DOWNLOAD
                        selectedTab = MainShellTab.DOWNLOAD
                    } else {
                        toolbarTitle = getString(R.string.manage)
                        uiManager.manageUI.setVersion(version, selectedProfile)
                        uiManager.switchUI(uiManager.manageUI)
                    }
                }
            }

            MainShellTab.DOWNLOAD -> {
                if (uiManager.currentUI !== uiManager.downloadUI) {
                    toolbarTitle = getString(R.string.download)
                    uiManager.switchUI(uiManager.downloadUI)
                }
            }

            MainShellTab.CONTROLLER -> {
                if (uiManager.currentUI !== uiManager.controllerUI) {
                    toolbarTitle = getString(R.string.controller)
                    uiManager.switchUI(uiManager.controllerUI)
                }
            }

            MainShellTab.SETTING -> {
                if (uiManager.currentUI !== uiManager.settingUI) {
                    toolbarTitle = getString(R.string.setting)
                    uiManager.switchUI(uiManager.settingUI)
                }
            }
        }
    }

    private fun onBackPressedFromShell() {
        if (::uiManager.isInitialized) {
            uiManager.onBackPressed()
        }
        selectedTab = menuItem
    }

    private fun onHomeAction() {
        if (!::uiManager.isInitialized) return
        if (uiManager.currentUI !== uiManager.mainUI) {
            setNavigationItemChecked(MainShellTab.HOME)
            uiManager.switchUI(uiManager.mainUI)
            menuItem = MainShellTab.HOME
        }
    }

    private fun onSettingsAction() {
        if (!::uiManager.isInitialized) return
        if (uiManager.currentUI !== uiManager.settingUI) {
            setNavigationItemChecked(MainShellTab.SETTING)
            uiManager.switchUI(uiManager.settingUI)
            menuItem = MainShellTab.SETTING
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event != null && event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (::uiManager.isInitialized) {
                uiManager.onBackPressed()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onPause() {
        super.onPause()
        if (::uiManager.isInitialized) {
            uiManager.onPause()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::uiManager.isInitialized) {
            uiManager.onResume()
        }
    }

    fun setNavigationItemChecked(itemId: MainShellTab?) {
        selectedTab = itemId
    }

    fun cleanItemChecked() {
        menuItem = null
        setNavigationItemChecked(null)
    }
}

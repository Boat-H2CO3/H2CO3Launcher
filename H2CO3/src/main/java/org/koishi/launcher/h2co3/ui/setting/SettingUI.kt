package org.koishi.launcher.h2co3.ui.setting

import android.content.Context
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.settings.SettingShellController
import org.koishi.launcher.h2co3.settings.SettingShellScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.manage.VersionSettingPage
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonUI
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private class SettingUIHost(
    private val context: Context
) {
    val container = H2CO3LauncherUILayout(context)
    var pageManager: SettingPageManager? = null
        private set
    val shellController = SettingShellController { index ->
        switchTab(index)
    }

    fun initPages() {
        pageManager = SettingPageManager(
            context,
            container,
            SettingPageManager.PAGE_ID_SETTING_GAME,
            null
        )
    }

    fun loadSelectedVersion() {
        val manager = pageManager ?: return
        val page = manager.getPageById(SettingPageManager.PAGE_ID_SETTING_GAME) as? VersionSettingPage
        page?.loadVersion(Profiles.getSelectedProfile(), null)
    }

    private fun switchTab(index: Int) {
        val manager = pageManager ?: return
        when (index) {
            1 -> manager.switchPage(SettingPageManager.PAGE_ID_SETTING_LAUNCHER)
            2 -> manager.switchPage(SettingPageManager.PAGE_ID_SETTING_HELP)
            3 -> manager.switchPage(SettingPageManager.PAGE_ID_SETTING_COMMUNITY)
            4 -> manager.switchPage(SettingPageManager.PAGE_ID_SETTING_ABOUT)
            else -> {
                manager.switchPage(SettingPageManager.PAGE_ID_SETTING_GAME)
                loadSelectedVersion()
            }
        }
    }

    fun onBackPressed(): Boolean {
        val manager = pageManager ?: return false
        if (manager.canReturn()) {
            manager.dismissCurrentTempPage()
            return true
        }
        return false
    }
}

/**
 * Compose shell for the settings tab: five top tabs and the legacy page
 * manager container hosting the Compose settings/help/community/about pages.
 */
class SettingUI private constructor(
    context: Context,
    parent: H2CO3LauncherUILayout,
    private val host: SettingUIHost
) : H2CO3LauncherCommonUI(
    context,
    parent,
    ComposePage.createView(context) {
        SettingShellScreen(
            controller = host.shellController,
            containerView = host.container
        )
    }
) {

    constructor(context: Context, parent: H2CO3LauncherUILayout) : this(
        context,
        parent,
        SettingUIHost(context)
    )

    init {
        host.initPages()
    }

    override fun onStart() {
        super.onStart()
        host.loadSelectedVersion()
    }

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onBackPressed() {
        if (!host.onBackPressed()) {
            super.onBackPressed()
        }
    }

    override fun onPause() {
        super.onPause()
        host.pageManager?.onPause()
    }

    override fun onResume() {
        super.onResume()
        host.pageManager?.onResume()
    }
}

package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import org.koishi.launcher.h2co3.download.DownloadShellController
import org.koishi.launcher.h2co3.download.DownloadShellScreen
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonUI
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.util.function.Consumer

private class DownloadUIHost(
    private val context: Context
) {
    val container = H2CO3LauncherUILayout(context)
    var pageManager: DownloadPageManager? = null
        private set
    val shellController = DownloadShellController { index ->
        pageManager?.switchPage(pageIdForTab(index))
    }

    fun initPages() {
        val manager = DownloadPageManager(
            context,
            container,
            DownloadPageManager.PAGE_ID_DOWNLOAD_GAME,
            null
        )
        pageManager = manager
        Profiles.registerVersionsListener(Consumer { profile -> loadVersions(profile) })
    }

    private fun loadVersions(profile: Profile) {
        if (profile == Profiles.getSelectedProfile()) {
            pageManager?.loadVersion(profile, null)
            profile.selectedVersionProperty().addListener(InvalidationListener {
                pageManager?.loadVersion(profile, null)
            })
        }
    }

    private fun pageIdForTab(index: Int): Int = when (index) {
        1 -> DownloadPageManager.PAGE_ID_DOWNLOAD_MODPACK
        2 -> DownloadPageManager.PAGE_ID_DOWNLOAD_MOD
        3 -> DownloadPageManager.PAGE_ID_DOWNLOAD_RESOURCE_PACK
        4 -> DownloadPageManager.PAGE_ID_DOWNLOAD_WORLD
        5 -> DownloadPageManager.PAGE_ID_DOWNLOAD_SHADER_PACK
        else -> DownloadPageManager.PAGE_ID_DOWNLOAD_GAME
    }
}

/**
 * Compose shell for the download tab: six top tabs and the legacy page
 * manager container hosting the Compose download pages and temp pages.
 */
class DownloadUI private constructor(
    context: Context,
    parent: H2CO3LauncherUILayout,
    private val host: DownloadUIHost
) : H2CO3LauncherCommonUI(
    context,
    parent,
    ComposePage.createView(context) {
        DownloadShellScreen(
            controller = host.shellController,
            containerView = host.container
        )
    }
) {

    constructor(context: Context, parent: H2CO3LauncherUILayout) : this(
        context,
        parent,
        DownloadUIHost(context)
    )

    init {
        host.initPages()
    }

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onBackPressed() {
        val manager = host.pageManager
        if (manager != null && manager.canReturn()) {
            manager.dismissCurrentTempPage()
        } else {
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

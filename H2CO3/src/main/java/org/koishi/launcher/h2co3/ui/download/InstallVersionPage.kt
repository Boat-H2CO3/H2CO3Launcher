package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.VersionListController
import org.koishi.launcher.h2co3.download.VersionListHost
import org.koishi.launcher.h2co3.download.VersionListScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.PageManager
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3core.download.RemoteVersion
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.time.Instant

private class InstallVersionPageHost(
    private val context: Context,
    private val parent: H2CO3LauncherUILayout
) : VersionListHost {
    override fun onVersionSelected(version: RemoteVersion) {
        val installerPage = InstallersPage(
            context,
            PageManager.PAGE_ID_TEMP,
            parent,
            R.layout.page_installer,
            version.gameVersion
        )
        DownloadPageManager.instance?.showTempPage(installerPage)
    }

    override fun formatDateTime(instant: Instant): String {
        return LocaleUtils.formatDateTime(context, instant)
    }

    override fun openWiki(release: Boolean, gameVersion: String) {
        val resId = if (release) R.string.wiki_release else R.string.wiki_snapshot
        AndroidUtils.openLink(context, context.getString(resId, gameVersion))
    }
}

private class InstallVersionPageDeps(
    val controller: VersionListController,
    val host: InstallVersionPageHost
)

private fun createInstallVersionPageDeps(
    context: Context,
    parent: H2CO3LauncherUILayout
): InstallVersionPageDeps {
    val host = InstallVersionPageHost(context, parent)
    val controller = VersionListController(
        host = host,
        libraryId = "game",
        gameVersion = "",
        showSearch = true,
        emptyAsFailure = false,
        filterBarByType = false
    )
    return InstallVersionPageDeps(controller, host)
}

/**
 * Compose replacement for the legacy "install game version" page in the
 * download tab: release/snapshot/old filters, search, refresh and version
 * selection leading to the installer page.
 */
class InstallVersionPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: InstallVersionPageDeps
) : H2CO3LauncherCommonPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        VersionListScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout
    ) : this(context, id, parent, createInstallVersionPageDeps(context, parent))

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onDestroy() {
        deps.controller.dispose()
        super.onDestroy()
    }
}

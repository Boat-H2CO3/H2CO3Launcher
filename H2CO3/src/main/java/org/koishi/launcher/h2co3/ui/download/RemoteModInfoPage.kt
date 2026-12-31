package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.RemoteModInfoController
import org.koishi.launcher.h2co3.download.RemoteModInfoHost
import org.koishi.launcher.h2co3.download.RemoteModInfoScreen
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.PageManager
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.util.ArrayList

private class RemoteModInfoDeps(
    val controller: RemoteModInfoController
)

private class RemoteModInfoPageHost(
    private val context: Context,
    private val parent: H2CO3LauncherUILayout,
    private val page: DownloadPage,
    private val version: Profile.ProfileVersion?,
    private val callback: RemoteModVersionPage.DownloadCallback?
) : RemoteModInfoHost {
    override val isChinese: Boolean
        get() = LocaleUtils.isChinese(context)

    override fun localizeCategory(categoryId: String): String {
        return page.getLocalizedCategory(categoryId)
    }

    override fun openLink(url: String) {
        AndroidUtils.openLink(context, url)
    }

    override fun openVersionList(gameVersion: String, versions: List<RemoteMod.Version>) {
        val versionPage = RemoteModVersionPage(
            context,
            PageManager.PAGE_ID_TEMP,
            parent,
            R.layout.page_download_addon_version,
            ArrayList(versions),
            version,
            callback,
            page
        )
        DownloadPageManager.instance?.showTempPage(versionPage)
    }
}

private fun createRemoteModInfoDeps(
    context: Context,
    parent: H2CO3LauncherUILayout,
    page: DownloadPage,
    addon: RemoteMod,
    version: Profile.ProfileVersion?,
    callback: RemoteModVersionPage.DownloadCallback?
): RemoteModInfoDeps {
    val host = RemoteModInfoPageHost(context, parent, page, version, callback)
    val controller = RemoteModInfoController(host, page.getRepository(), addon)
    return RemoteModInfoDeps(controller)
}

/**
 * Compose replacement for the legacy remote add-on details page.
 */
class RemoteModInfoPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: RemoteModInfoDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        RemoteModInfoScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        page: DownloadPage,
        addon: RemoteMod,
        version: Profile.ProfileVersion?,
        callback: RemoteModVersionPage.DownloadCallback?
    ) : this(
        context,
        id,
        parent,
        createRemoteModInfoDeps(context, parent, page, addon, version, callback)
    )

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }

    override fun onDestroy() {
        deps.controller.dispose()
        super.onDestroy()
    }
}

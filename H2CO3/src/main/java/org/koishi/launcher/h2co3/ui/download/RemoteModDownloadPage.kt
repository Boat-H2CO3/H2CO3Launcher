package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import org.koishi.launcher.h2co3.download.RemoteModDownloadController
import org.koishi.launcher.h2co3.download.RemoteModDownloadHost
import org.koishi.launcher.h2co3.download.RemoteModDownloadScreen
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.PageManager
import org.koishi.launcher.h2co3.ui.UIManager
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private class RemoteModDownloadDeps(
    val controller: RemoteModDownloadController
)

private class RemoteModDownloadPageHost(
    private val context: Context,
    private val parent: H2CO3LauncherUILayout,
    private val version: Profile.ProfileVersion?,
    private val callback: RemoteModVersionPage.DownloadCallback?,
    private val lastPage: RemoteModVersionPage,
    private val downloadPage: DownloadPage
) : RemoteModDownloadHost {
    override val isChinese: Boolean
        get() = LocaleUtils.isChinese(context)

    override fun openAddon(mod: RemoteMod) {
        val infoPage = RemoteModInfoPage(
            context,
            PageManager.PAGE_ID_TEMP,
            parent,
            downloadPage,
            mod,
            version,
            callback
        )
        DownloadPageManager.instance?.showTempPage(infoPage)
    }

    override fun download(file: RemoteMod.Version) {
        lastPage.download(file)
    }

    override fun saveAs(file: RemoteMod.Version) {
        lastPage.saveAs(file)
    }

    override fun back() {
        UIManager.instance.onBackPressed()
    }
}

private fun createRemoteModDownloadDeps(
    context: Context,
    parent: H2CO3LauncherUILayout,
    version: Profile.ProfileVersion?,
    modVersion: RemoteMod.Version,
    callback: RemoteModVersionPage.DownloadCallback?,
    lastPage: RemoteModVersionPage,
    downloadPage: DownloadPage
): RemoteModDownloadDeps {
    val host = RemoteModDownloadPageHost(context, parent, version, callback, lastPage, downloadPage)
    val controller = RemoteModDownloadController(host, downloadPage.getRepository(), modVersion)
    return RemoteModDownloadDeps(controller)
}

/**
 * Compose replacement for the legacy remote add-on version details page.
 */
class RemoteModDownloadPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: RemoteModDownloadDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        RemoteModDownloadScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        version: Profile.ProfileVersion?,
        modVersion: RemoteMod.Version,
        callback: RemoteModVersionPage.DownloadCallback?,
        lastPage: RemoteModVersionPage,
        downloadPage: DownloadPage
    ) : this(
        context,
        id,
        parent,
        createRemoteModDownloadDeps(context, parent, version, modVersion, callback, lastPage, downloadPage)
    )

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }

    override fun onDestroy() {
        deps.controller.dispose()
        super.onDestroy()
    }
}

package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import org.koishi.launcher.h2co3.download.RemoteModDownloadController
import org.koishi.launcher.h2co3.download.RemoteModDownloadHost
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.mod.RemoteModRepository
import org.koishi.launcher.h2co3core.util.LocaleUtils

private class RemoteModDownloadHostImpl(
    private val context: Context,
    private val openAddonAction: (RemoteMod) -> Unit,
    private val downloadAction: (RemoteMod.Version) -> Unit,
    private val saveAsAction: (RemoteMod.Version) -> Unit,
    private val backAction: () -> Unit
) : RemoteModDownloadHost {
    override val isChinese: Boolean
        get() = LocaleUtils.isChinese(context)

    override fun openAddon(mod: RemoteMod) {
        openAddonAction(mod)
    }

    override fun download(file: RemoteMod.Version) {
        downloadAction(file)
    }

    override fun saveAs(file: RemoteMod.Version) {
        saveAsAction(file)
    }

    override fun back() {
        backAction()
    }
}

internal fun createRemoteModDownloadController(
    context: Context,
    repository: RemoteModRepository,
    modVersion: RemoteMod.Version,
    openAddon: (RemoteMod) -> Unit,
    download: (RemoteMod.Version) -> Unit,
    saveAs: (RemoteMod.Version) -> Unit,
    back: () -> Unit
): RemoteModDownloadController {
    val host = RemoteModDownloadHostImpl(context, openAddon, download, saveAs, back)
    return RemoteModDownloadController(host, repository, modVersion)
}

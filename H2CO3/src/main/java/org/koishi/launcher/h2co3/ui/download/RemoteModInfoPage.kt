package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import org.koishi.launcher.h2co3.download.RemoteModInfoController
import org.koishi.launcher.h2co3.download.RemoteModInfoHost
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.mod.RemoteModRepository
import org.koishi.launcher.h2co3core.util.LocaleUtils

private class RemoteModInfoHostImpl(
    private val context: Context,
    private val localizeCategory: (String) -> String,
    private val openVersions: (List<RemoteMod.Version>) -> Unit
) : RemoteModInfoHost {
    override val isChinese: Boolean
        get() = LocaleUtils.isChinese(context)

    override fun localizeCategory(categoryId: String): String {
        return localizeCategory(categoryId)
    }

    override fun openLink(url: String) {
        AndroidUtils.openLink(context, url)
    }

    override fun openVersionList(gameVersion: String, versions: List<RemoteMod.Version>) {
        openVersions(ArrayList(versions))
    }
}

internal fun createRemoteModInfoController(
    context: Context,
    repository: RemoteModRepository,
    addon: RemoteMod,
    localizeCategory: (String) -> String,
    openVersions: (List<RemoteMod.Version>) -> Unit
): RemoteModInfoController {
    val host = RemoteModInfoHostImpl(context, localizeCategory, openVersions)
    return RemoteModInfoController(host, repository, addon)
}

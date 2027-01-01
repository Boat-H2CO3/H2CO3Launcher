package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.VersionListController
import org.koishi.launcher.h2co3.download.VersionListHost
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3core.download.RemoteVersion
import org.koishi.launcher.h2co3core.util.LocaleUtils
import java.time.Instant

private class InstallVersionHost(
    private val context: Context,
    private val openInstaller: (String) -> Unit
) : VersionListHost {
    override fun onVersionSelected(version: RemoteVersion) {
        openInstaller(version.gameVersion)
    }

    override fun formatDateTime(instant: Instant): String {
        return LocaleUtils.formatDateTime(context, instant)
    }

    override fun openWiki(release: Boolean, gameVersion: String) {
        val resId = if (release) R.string.wiki_release else R.string.wiki_snapshot
        AndroidUtils.openLink(context, context.getString(resId, gameVersion))
    }
}

internal fun createInstallVersionController(
    context: Context,
    openInstaller: (String) -> Unit
): VersionListController {
    val host = InstallVersionHost(context, openInstaller)
    return VersionListController(
        host = host,
        libraryId = "game",
        gameVersion = "",
        showSearch = true,
        emptyAsFailure = false,
        filterBarByType = false
    )
}

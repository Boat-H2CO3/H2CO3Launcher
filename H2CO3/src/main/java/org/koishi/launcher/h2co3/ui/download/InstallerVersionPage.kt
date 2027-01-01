package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import android.widget.Toast
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.VersionListController
import org.koishi.launcher.h2co3.download.VersionListHost
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3core.download.RemoteVersion
import org.koishi.launcher.h2co3core.util.LocaleUtils
import java.time.Instant

private class InstallerVersionHost(
    private val context: Context,
    private val isActive: () -> Boolean,
    private val callback: (RemoteVersion) -> Unit
) : VersionListHost {

    override fun onVersionSelected(version: RemoteVersion) {
        callback(version)
    }

    override fun formatDateTime(instant: Instant): String {
        return LocaleUtils.formatDateTime(context, instant)
    }

    override fun openWiki(release: Boolean, gameVersion: String) {
        val resId = if (release) R.string.wiki_release else R.string.wiki_snapshot
        AndroidUtils.openLink(context, context.getString(resId, gameVersion))
    }

    override fun onEmptyVersions() {
        Toast.makeText(context, context.getString(R.string.download_failed_empty), Toast.LENGTH_SHORT).show()
    }

    override fun isActive(): Boolean = isActive()
}

fun createInstallerVersionController(
    context: Context,
    gameVersion: String,
    libraryId: String,
    isActive: () -> Boolean,
    callback: (RemoteVersion) -> Unit
): VersionListController {
    val host = InstallerVersionHost(context, isActive, callback)
    return VersionListController(
        host = host,
        libraryId = libraryId,
        gameVersion = gameVersion,
        showSearch = false,
        emptyAsFailure = true,
        filterBarByType = true
    )
}

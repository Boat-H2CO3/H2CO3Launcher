package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import android.widget.Toast
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.VersionListController
import org.koishi.launcher.h2co3.download.VersionListHost
import org.koishi.launcher.h2co3.download.VersionListScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3core.download.RemoteVersion
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.time.Instant

private class InstallerVersionPageHost(
    private val context: Context,
    private val callback: InstallerVersionPage.Callback
) : VersionListHost {
    var page: InstallerVersionPage? = null

    override fun onVersionSelected(version: RemoteVersion) {
        callback.onSelect(version)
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

    override fun isActive(): Boolean = page?.isShowing ?: true
}

private class InstallerVersionPageDeps(
    val controller: VersionListController,
    val host: InstallerVersionPageHost
)

private fun createInstallerVersionPageDeps(
    context: Context,
    gameVersion: String,
    libraryId: String,
    callback: InstallerVersionPage.Callback
): InstallerVersionPageDeps {
    val host = InstallerVersionPageHost(context, callback)
    val controller = VersionListController(
        host = host,
        libraryId = libraryId,
        gameVersion = gameVersion,
        showSearch = false,
        emptyAsFailure = true,
        filterBarByType = true
    )
    return InstallerVersionPageDeps(controller, host)
}

/**
 * Compose replacement for the legacy installer-library version chooser temp
 * page: type filters (when the library has types), refresh and selection
 * callback back to the installer list.
 */
class InstallerVersionPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: InstallerVersionPageDeps
) : H2CO3LauncherTempPage(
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
        parent: H2CO3LauncherUILayout,
        gameVersion: String,
        libraryId: String,
        callback: Callback
    ) : this(context, id, parent, createInstallerVersionPageDeps(context, gameVersion, libraryId, callback))

    init {
        deps.host.page = this
    }

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }

    override fun onDestroy() {
        deps.controller.dispose()
        super.onDestroy()
    }

    fun interface Callback {
        fun onSelect(remoteVersion: RemoteVersion)
    }
}

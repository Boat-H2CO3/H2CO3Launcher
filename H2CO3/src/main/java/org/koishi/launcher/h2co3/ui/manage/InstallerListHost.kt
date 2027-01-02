package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3core.download.RemoteVersion
import org.koishi.launcher.h2co3core.game.Version

/**
 * App-side host bridge for installer list page actions that still rely on the
 * legacy version chooser page, file picker, dialogs or task dialogs.
 */
interface InstallerListHost {
    fun openVersionChooser(
        profile: Profile,
        version: Version,
        versionId: String,
        gameVersion: String?,
        libraryId: String,
        currentVersion: String?,
        onRefresh: Runnable
    )

    fun removeLibrary(
        profile: Profile,
        version: Version,
        libraryId: String,
        onRefresh: Runnable
    )

    fun installOffline(
        profile: Profile,
        version: Version,
        versionId: String,
        onRefresh: Runnable
    )
}

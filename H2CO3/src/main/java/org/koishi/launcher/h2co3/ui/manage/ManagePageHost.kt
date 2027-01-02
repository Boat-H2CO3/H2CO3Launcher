package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3.setting.Profile

/**
 * App-side host bridge for the manage home actions that still rely on the
 * legacy version utilities, file browser, dialogs and progress dialog.
 */
interface ManagePageHost {
    fun browse(profile: Profile, version: String, dir: String)
    fun browseLauncherLog(profile: Profile, version: String)
    fun updateGame(profile: Profile, version: String)
    fun rename(profile: Profile, version: String)
    fun duplicate(profile: Profile, version: String)
    fun export(profile: Profile, version: String)
    fun redownloadAssetIndex(profile: Profile, version: String)
    fun clearLibraries(profile: Profile)
    fun clearJunkFiles(profile: Profile, version: String)
}

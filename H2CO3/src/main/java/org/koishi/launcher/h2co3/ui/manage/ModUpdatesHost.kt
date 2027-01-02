package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3core.mod.LocalModFile
import org.koishi.launcher.h2co3core.mod.RemoteMod

/**
 * One mod update candidate shown on [ModUpdatesScreen]. The data stays the
 * legacy [LocalModFile.ModUpdate] so update/download logic is unchanged.
 */
data class ModUpdateRow(
    val data: LocalModFile.ModUpdate,
    val fileName: String,
    val currentVersion: String,
    val targetVersion: String,
    val source: String,
    val enabled: Boolean
)

/**
 * Host bridge for mod update operations that still use legacy task/dialog UI
 * (update task with TaskDialog, CSV export, page dismissal).
 */
interface ModUpdatesHost {
    fun updateMods(rows: List<ModUpdateRow>)
    fun exportList(rows: List<ModUpdateRow>)
    fun dismiss()
}

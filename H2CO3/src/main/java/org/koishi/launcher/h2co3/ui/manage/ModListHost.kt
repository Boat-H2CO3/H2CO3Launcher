package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3core.mod.LocalModFile
import org.koishi.launcher.h2co3core.mod.ModManager

/**
 * Host bridge for local mod list actions that still use legacy pickers,
 * dialogs and update-check tasks.
 */
interface ModListHost {
    fun confirmRemove(onConfirm: Runnable)
    fun addMods(modManager: ModManager, onFinished: Runnable)
    fun showModInfo(localModFile: LocalModFile)
    fun showRollback(from: LocalModFile, onRolledBack: Runnable)
    fun checkUpdates(
        profile: Profile,
        versionId: String,
        modManager: ModManager,
        selectedOnly: Boolean,
        selectedMods: List<LocalModFile>,
        onRefresh: Runnable
    )
}

package org.koishi.launcher.h2co3.ui.manage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.mod.LocalModFile
import org.koishi.launcher.h2co3core.mod.RemoteMod

/**
 * Holds the mod update candidates and their enabled checkboxes. Actual update
 * task, CSV export and page dismissal remain behind [ModUpdatesHost].
 */
class ModUpdatesController(
    private val host: ModUpdatesHost,
    updates: List<LocalModFile.ModUpdate>
) {
    var rows by mutableStateOf(updates.map(::toRow))
        private set

    private var disposed = false

    fun setEnabled(row: ModUpdateRow, enabled: Boolean) {
        if (disposed) return
        rows = rows.map { current ->
            if (current.data === row.data) current.copy(enabled = enabled) else current
        }
    }

    fun updateMods() {
        if (!disposed) host.updateMods(rows)
    }

    fun exportList() {
        if (!disposed) host.exportList(rows)
    }

    fun cancel() {
        if (!disposed) host.dismiss()
    }

    fun dispose() {
        disposed = true
    }

    private fun toRow(data: LocalModFile.ModUpdate): ModUpdateRow {
        val localMod = data.getLocalMod()
        val enabled = !localMod.getModManager().isDisabled(localMod.getFile())
        val source = when (data.getCurrentVersion().getSelf().getType()) {
            RemoteMod.Type.CURSEFORGE -> AppEnv.getString("mods_curseforge")
            RemoteMod.Type.MODRINTH -> AppEnv.getString("mods_modrinth")
            else -> ""
        }
        return ModUpdateRow(
            data = data,
            fileName = localMod.getFileName(),
            currentVersion = data.getCurrentVersion().getVersion(),
            targetVersion = data.getCandidates()[0].getVersion(),
            source = source,
            enabled = enabled
        )
    }
}

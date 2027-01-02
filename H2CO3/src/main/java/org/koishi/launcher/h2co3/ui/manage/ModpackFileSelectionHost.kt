package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3core.mod.ModpackExportInfo
import java.io.File

/**
 * App-side bridge for the modpack file selection page: exposes the instance
 * run directory and starts the legacy export task/dialog pipeline.
 */
interface ModpackFileSelectionHost {
    val runDirectory: File

    fun startExport(modpackType: String, exportInfo: ModpackExportInfo, modpackFile: File)
}

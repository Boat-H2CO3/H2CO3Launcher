package org.koishi.launcher.h2co3.ui.manage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3core.util.StringUtils
import org.koishi.launcher.h2co3core.util.platform.OperatingSystem
import java.io.File

interface WorldExportHost {
    fun export(worldName: String, fileName: String)
}

class WorldExportController(
    worldName: String,
    parentDirectory: String,
    private val host: WorldExportHost
) {
    private val parent: File = File(parentDirectory)

    var fileName by mutableStateOf("$worldName.zip")
    var name by mutableStateOf(worldName)

    val canExport: Boolean
        get() = name.isNotEmpty() &&
            StringUtils.isNotBlank(fileName) &&
            OperatingSystem.isNameValid(fileName) &&
            !File(parent, fileName).exists()

    fun submit(): Boolean {
        if (!canExport) return false
        host.export(name, fileName)
        return true
    }
}

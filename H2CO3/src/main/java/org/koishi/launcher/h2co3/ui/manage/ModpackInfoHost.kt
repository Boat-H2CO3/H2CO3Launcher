package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3core.mod.ModpackExportInfo
import java.io.File

/**
 * App-side bridge for the modpack export info form. Profile/account lookups,
 * folder browsing and opening the next export step stay in the app module.
 */
interface ModpackInfoHost {
    val versionName: String
    val defaultName: String
    val defaultAuthor: String
    val defaultVersion: String
    val initialMinMemory: Int
    val initialLaunchArguments: String
    val initialJavaArguments: String
    val authlibServerNames: List<String>

    fun authlibServerUrl(name: String): String?
    fun chooseFolder(onSelected: OnFolderSelected)
    fun openFileSelection(exportInfo: ModpackExportInfo, file: File)

    fun interface OnFolderSelected {
        fun onSelected(path: String)
    }
}

/**
 * Subset of [ModpackExportInfo.Options] required by the Compose form.
 */
data class ModpackInfoOptions(
    val requireUrl: Boolean = false,
    val requireForceUpdate: Boolean = false,
    val requireFileApi: Boolean = false,
    val validateFileApi: Boolean = false,
    val requireMinMemory: Boolean = false,
    val requireAuthlibInjectorServer: Boolean = false,
    val requireLaunchArguments: Boolean = false,
    val requireJavaArguments: Boolean = false,
    val requireOrigins: Boolean = false
) {
    companion object {
        fun from(options: ModpackExportInfo.Options): ModpackInfoOptions = ModpackInfoOptions(
            requireUrl = options.isRequireUrl,
            requireForceUpdate = options.isRequireForceUpdate,
            requireFileApi = options.isRequireFileApi,
            validateFileApi = options.isValidateFileApi,
            requireMinMemory = options.isRequireMinMemory,
            requireAuthlibInjectorServer = options.isRequireAuthlibInjectorServer,
            requireLaunchArguments = options.isRequireLaunchArguments,
            requireJavaArguments = options.isRequireJavaArguments,
            requireOrigins = options.isRequireOrigins
        )
    }
}

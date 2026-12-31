package org.koishi.launcher.h2co3.download

import androidx.annotation.DrawableRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.feature.download.R
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.download.LibraryAnalyzer.LibraryType
import org.koishi.launcher.h2co3core.download.LibraryAnalyzer.LibraryType.*
import org.koishi.launcher.h2co3core.download.RemoteVersion
import org.koishi.launcher.h2co3core.util.versioning.VersionNumber

data class GameInstallerRow(
    val libraryId: String,
    val name: String,
    val version: String?,
    val stateText: String,
    val iconRes: Int,
    val removable: Boolean,
    val selectable: Boolean
)

/**
 * App-side actions for the new-game installer page: opening the library
 * version chooser and starting the game build task.
 */
interface GameInstallerHost {
    fun chooseVersion(libraryId: String, onSelected: (RemoteVersion) -> Unit)

    fun install(gameVersion: String, name: String, libraries: Map<String, RemoteVersion>)
}

/**
 * State and behavior for the new-game installer page: library compatibility
 * rules, selectable/removable rows, generated instance name and install
 * dispatch for the chosen loader versions.
 */
class GameInstallerController(
    private val host: GameInstallerHost,
    private val gameVersion: String
) {
    private val libraryTypes: List<LibraryType> = when {
        VersionNumber.compare(gameVersion, "1.13") < 0 ->
            listOf(FORGE, LITELOADER, OPTIFINE)
        else ->
            listOf(FORGE, NEO_FORGE, OPTIFINE, FABRIC, FABRIC_API, QUILT, QUILT_API)
    }

    var versionName by mutableStateOf(gameVersion)
        private set
    var rows by mutableStateOf<List<GameInstallerRow>>(emptyList())
        private set

    private var selectedVersions: Map<String, RemoteVersion> = emptyMap()
    private var nameManuallyModified = false

    init {
        recomputeRows()
    }

    fun updateVersionName(value: String) {
        if (value != generateVersionName()) {
            nameManuallyModified = true
        }
        versionName = value
    }

    fun selectLibrary(libraryId: String) {
        val row = rows.firstOrNull { it.libraryId == libraryId } ?: return
        if (!row.selectable) return
        host.chooseVersion(libraryId) { version ->
            selectedVersions = selectedVersions + (libraryId to version)
            refreshAfterSelectionChange()
        }
    }

    fun removeLibrary(libraryId: String) {
        if (!selectedVersions.containsKey(libraryId)) return
        selectedVersions = selectedVersions - libraryId
        refreshAfterSelectionChange()
    }

    fun install() {
        host.install(gameVersion, versionName, selectedVersions.toMap())
    }

    private fun refreshAfterSelectionChange() {
        recomputeRows()
        if (!nameManuallyModified) {
            versionName = generateVersionName()
        }
    }

    private fun recomputeRows() {
        rows = libraryTypes.map { type ->
            val libraryId = type.patchId
            val selected = selectedVersions[libraryId]
            val incompatibleId = incompatibles[libraryId].orEmpty()
                .firstOrNull { selectedVersions.containsKey(it) }
            val stateText = when {
                incompatibleId != null -> AppEnv.getString(
                    "install_installer_incompatible",
                    libraryName(incompatibleId)
                )
                selected == null -> AppEnv.getString("install_installer_not_installed")
                else -> selected.selfVersion
            }
            GameInstallerRow(
                libraryId = libraryId,
                name = libraryName(libraryId),
                version = selected?.selfVersion,
                stateText = stateText,
                iconRes = iconFor(type),
                removable = selected != null,
                selectable = incompatibleId == null
            )
        }
    }

    private fun generateVersionName(): String {
        val builder = StringBuilder(gameVersion)
        val nameOrder = listOf(FABRIC, FORGE, NEO_FORGE, LITELOADER, OPTIFINE, QUILT)
        for (type in nameOrder) {
            if (selectedVersions.containsKey(type.patchId)) {
                builder.append("-").append(loaderName(type))
            }
        }
        return builder.toString()
    }

    private fun libraryName(libraryId: String): String {
        return AppEnv.getString("install_installer_" + libraryId.replace("-", "_").replace(".", "_"))
    }

    private fun loaderName(type: LibraryType): String {
        return when (type) {
            FORGE -> AppEnv.getString("install_installer_forge")
            NEO_FORGE -> AppEnv.getString("install_installer_neoforge")
            FABRIC -> AppEnv.getString("install_installer_fabric")
            LITELOADER -> AppEnv.getString("install_installer_liteloader")
            QUILT -> AppEnv.getString("install_installer_quilt")
            OPTIFINE -> AppEnv.getString("install_installer_optifine")
            else -> ""
        }
    }

    @DrawableRes
    private fun iconFor(type: LibraryType): Int {
        return when (type) {
            FORGE -> R.drawable.feature_download_img_forge
            NEO_FORGE -> R.drawable.feature_download_img_neoforge
            LITELOADER -> R.drawable.feature_download_img_chicken
            OPTIFINE -> R.drawable.feature_download_img_optifine
            FABRIC, FABRIC_API -> R.drawable.feature_download_img_fabric
            QUILT, QUILT_API -> R.drawable.feature_download_img_quilt
            else -> R.drawable.feature_download_img_grass
        }
    }

    companion object {
        private val incompatibles: Map<String, List<String>> = mapOf(
            FORGE.patchId to listOf(
                FABRIC.patchId, QUILT.patchId, NEO_FORGE.patchId,
                FABRIC_API.patchId, QUILT_API.patchId
            ),
            NEO_FORGE.patchId to listOf(
                FORGE.patchId, FABRIC.patchId, QUILT.patchId, OPTIFINE.patchId,
                LITELOADER.patchId, FABRIC_API.patchId, QUILT_API.patchId
            ),
            FABRIC.patchId to listOf(
                FORGE.patchId, QUILT.patchId, NEO_FORGE.patchId, OPTIFINE.patchId,
                LITELOADER.patchId, QUILT_API.patchId
            ),
            QUILT.patchId to listOf(
                FORGE.patchId, FABRIC.patchId, NEO_FORGE.patchId, OPTIFINE.patchId,
                LITELOADER.patchId, FABRIC_API.patchId
            ),
            OPTIFINE.patchId to listOf(
                FABRIC.patchId, QUILT.patchId, NEO_FORGE.patchId,
                FABRIC_API.patchId, QUILT_API.patchId
            ),
            LITELOADER.patchId to listOf(
                FABRIC.patchId, QUILT.patchId, NEO_FORGE.patchId,
                FABRIC_API.patchId, QUILT_API.patchId
            ),
            FABRIC_API.patchId to listOf(
                FORGE.patchId, QUILT_API.patchId, NEO_FORGE.patchId,
                LITELOADER.patchId, OPTIFINE.patchId
            ),
            QUILT_API.patchId to listOf(
                FORGE.patchId, FABRIC.patchId, FABRIC_API.patchId, NEO_FORGE.patchId,
                LITELOADER.patchId, OPTIFINE.patchId
            )
        )
    }
}

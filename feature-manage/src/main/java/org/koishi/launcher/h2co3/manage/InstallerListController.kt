package org.koishi.launcher.h2co3.manage

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.feature.manage.R
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.download.LibraryAnalyzer
import org.koishi.launcher.h2co3core.download.LibraryAnalyzer.LibraryType
import org.koishi.launcher.h2co3core.download.LibraryAnalyzer.LibraryType.*
import org.koishi.launcher.h2co3core.game.Version
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.util.versioning.VersionNumber
import java.util.concurrent.CompletableFuture
import java.util.function.Supplier

data class InstallerRow(
    val libraryId: String,
    val name: String,
    val version: String?,
    val stateText: String,
    val iconRes: Int,
    val removable: Boolean,
    val selectable: Boolean,
    val upgradable: Boolean
)

private data class InstallerAnalyzerResult(
    val gameVersion: String?,
    val analyzer: LibraryAnalyzer
)

class InstallerListController(
    private val context: Context,
    private val host: InstallerListHost
) {
    var items by mutableStateOf<List<InstallerRow>>(emptyList())
        private set

    private var profile: Profile? = null
    private var versionId: String? = null
    private var version: Version? = null
    private var gameVersion: String? = null
    private var generation = 0

    fun loadVersion(profile: Profile?, versionId: String?) {
        this.profile = profile
        this.versionId = versionId
        if (profile == null || versionId == null) {
            version = null
            gameVersion = null
            generation++
            items = emptyList()
            return
        }
        val version = profile.repository.getVersion(versionId) ?: run {
            this.version = null
            gameVersion = null
            generation++
            items = emptyList()
            return
        }
        this.version = version
        gameVersion = null
        val gen = ++generation
        CompletableFuture.supplyAsync(Supplier {
            val gv = profile.repository.getGameVersion(version).orElse(null)
            gameVersion = gv
            val analyzer = LibraryAnalyzer.analyze(profile.repository.getResolvedPreservingPatchesVersion(versionId), gv)
            InstallerAnalyzerResult(gv, analyzer)
        }).thenAcceptAsync({ result ->
            if (gen != generation) return@thenAcceptAsync
            gameVersion = result.gameVersion
            items = buildRows(result.gameVersion, result.analyzer)
        }, Schedulers.androidUIThread())
    }

    fun select(row: InstallerRow) {
        if (!row.selectable) return
        val profile = profile ?: return
        val version = version ?: return
        val versionId = versionId ?: return
        host.openVersionChooser(
            profile,
            version,
            versionId,
            gameVersion,
            row.libraryId,
            row.version,
            Runnable { reload() }
        )
    }

    fun remove(row: InstallerRow) {
        if (!row.removable) return
        val profile = profile ?: return
        val version = version ?: return
        host.removeLibrary(profile, version, row.libraryId, Runnable { reload() })
    }

    fun installOffline() {
        val profile = profile ?: return
        val version = version ?: return
        val versionId = versionId ?: return
        host.installOffline(profile, version, versionId, Runnable { reload() })
    }

    private fun reload() {
        loadVersion(profile, versionId)
    }

    private fun buildRows(gameVersion: String?, analyzer: LibraryAnalyzer): List<InstallerRow> {
        val types = when {
            gameVersion == null -> listOf(FORGE, NEO_FORGE, LITELOADER, OPTIFINE, FABRIC, FABRIC_API, QUILT, QUILT_API)
            VersionNumber.compare(gameVersion, "1.13") < 0 -> listOf(FORGE, LITELOADER, OPTIFINE)
            else -> listOf(FORGE, NEO_FORGE, OPTIFINE, FABRIC, FABRIC_API, QUILT, QUILT_API)
        }
        val versions = types.associate { type ->
            type.patchId to analyzer.getVersion(type.patchId).orElse(null)
        }
        val visibleTypes = types.filter {
            !it.patchId.contains("fabric-api") && !it.patchId.contains("quilt-api")
        }
        return visibleTypes.map { type ->
            val id = type.patchId
            val libraryVersion = versions[id]
            val incompatibleId = incompatibles[id].orEmpty().firstOrNull { versions[it] != null }
            val stateText = when {
                incompatibleId != null -> AppEnv.getString(
                    "install_installer_incompatible",
                    AppEnv.getString("install_installer_" + incompatibleId.replace("-", "_"))
                )
                libraryVersion == null -> AppEnv.getString("install_installer_not_installed")
                else -> libraryVersion
            }
            InstallerRow(
                libraryId = id,
                name = AppEnv.getString("install_installer_" + id.replace(".", "_").replace("-", "_")),
                version = libraryVersion,
                stateText = stateText,
                iconRes = iconFor(type),
                removable = libraryVersion != null,
                selectable = incompatibleId == null,
                upgradable = libraryVersion != null &&
                    analyzer.getLibraryStatus(id) == LibraryAnalyzer.LibraryMark.LibraryStatus.CLEAR
            )
        }
    }

    private fun iconFor(type: LibraryType): Int = when (type) {
        FORGE -> R.drawable.feature_manage_img_forge
        NEO_FORGE -> R.drawable.feature_manage_img_neoforge
        LITELOADER -> R.drawable.feature_manage_img_chicken
        OPTIFINE -> R.drawable.feature_manage_img_optifine
        FABRIC, FABRIC_API -> R.drawable.feature_manage_img_fabric
        QUILT, QUILT_API -> R.drawable.feature_manage_img_quilt
        else -> R.drawable.feature_manage_img_grass
    }

    companion object {
        private val incompatibles: Map<String, List<String>> = mapOf(
            FORGE.patchId to listOf(FABRIC.patchId, QUILT.patchId, NEO_FORGE.patchId),
            NEO_FORGE.patchId to listOf(FORGE.patchId, FABRIC.patchId, QUILT.patchId, OPTIFINE.patchId, LITELOADER.patchId),
            FABRIC.patchId to listOf(FORGE.patchId, QUILT.patchId, NEO_FORGE.patchId, OPTIFINE.patchId, LITELOADER.patchId),
            QUILT.patchId to listOf(FORGE.patchId, FABRIC.patchId, NEO_FORGE.patchId, OPTIFINE.patchId, LITELOADER.patchId),
            OPTIFINE.patchId to listOf(FABRIC.patchId, QUILT.patchId, NEO_FORGE.patchId),
            LITELOADER.patchId to listOf(FABRIC.patchId, QUILT.patchId, NEO_FORGE.patchId)
        )
    }
}

package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.mod.ModTranslations
import org.koishi.launcher.h2co3core.download.LibraryAnalyzer
import org.koishi.launcher.h2co3core.mod.LocalModFile
import org.koishi.launcher.h2co3core.mod.ModLoaderType
import org.koishi.launcher.h2co3core.mod.ModManager
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3core.util.StringUtils
import java.io.IOException
import java.io.UncheckedIOException
import java.util.ArrayList
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.function.BiConsumer
import java.util.function.Supplier
import java.util.logging.Level
import java.util.regex.Pattern

data class ModRow(
    val localModFile: LocalModFile,
    val title: String,
    val subtitle: String,
    val tag: String,
    val active: Boolean,
    val selected: Boolean,
    val hasOldFiles: Boolean,
    val remoteTitle: String? = null,
    val remoteIconUrl: String? = null,
    val remoteRequested: Boolean = false
)

/**
 * State and core operations for the Compose local mod list page. Scan, search,
 * selection, enable/disable, remove and remote metadata lookup keep the legacy
 * behavior; file pickers, dialogs and update checking stay behind [ModListHost].
 */
class ModListController(
    private val context: Context,
    private val host: ModListHost
) {
    var modded by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var items by mutableStateOf<List<ModRow>>(emptyList())
        private set
    var searchText by mutableStateOf("")
        private set

    private var profile: Profile? = null
    private var versionId: String? = null
    private var modManager: ModManager? = null
    private var allRows: List<ModRow> = emptyList()
    private var searching = false
    private var fileFilter: ((String) -> Boolean)? = null
    private var generation = 0
    private var disposed = false

    private val remotePending: MutableSet<LocalModFile> =
        Collections.newSetFromMap(IdentityHashMap())

    fun loadVersion(profile: Profile?, versionId: String?) {
        if (disposed) return
        this.profile = profile
        this.versionId = versionId
        if (profile == null || versionId == null) {
            modded = false
            modManager = null
            allRows = emptyList()
            items = emptyList()
            loading = false
            return
        }

        clearSelection()
        cancelSearch()
        val repository = profile.getRepository()
        val resolved = repository.getResolvedPreservingPatchesVersion(versionId)
        val analyzer = LibraryAnalyzer.analyze(resolved, repository.getGameVersion(resolved).orElse(null))
        modded = analyzer.hasModLoader()
        loadMods(profile.getRepository().getModManager(versionId))
    }

    fun refresh() {
        val manager = modManager ?: return
        if (disposed) return
        loadMods(manager)
    }

    fun updateSearchText(value: String) {
        searchText = value
    }

    fun search() {
        if (disposed) return
        clearSelection()
        searching = true
        val query = searchText
        when {
            query.isBlank() -> fileFilter = null
            query.startsWith("regex:") -> {
                try {
                    val pattern = Pattern.compile(query.substring("regex:".length))
                    fileFilter = { name -> pattern.matcher(name).find() }
                } catch (t: Throwable) {
                    Logging.LOG.log(Level.WARNING, "Illegal regular expression", t)
                    fileFilter = { false }
                }
            }

            else -> {
                val lowerQuery = query.lowercase(Locale.ROOT)
                fileFilter = { name -> name.lowercase(Locale.ROOT).contains(lowerQuery) }
            }
        }
        rebuildVisible()
    }

    fun selectAll() {
        if (disposed) return
        val visible = Collections.newSetFromMap(IdentityHashMap<LocalModFile, Boolean>())
        items.forEach { visible.add(it.localModFile) }
        updateAllRows { row -> row.copy(selected = visible.contains(row.localModFile)) }
    }

    fun cancelSelection() {
        if (disposed) return
        clearSelection()
    }

    fun toggleSelected(row: ModRow) {
        if (disposed) return
        updateAllRows { current ->
            if (current.localModFile === row.localModFile) current.copy(selected = !current.selected) else current
        }
    }

    fun setActive(row: ModRow, active: Boolean) {
        if (disposed) return
        val local = row.localModFile
        local.setActive(active)
        updateAllRows { current ->
            if (current.localModFile === local) current.copy(active = local.isActive()) else current
        }
    }

    fun requestRemove() {
        if (disposed) return
        host.confirmRemove(Runnable { removeSelected() })
    }

    fun add() {
        if (disposed) return
        val manager = modManager ?: return
        host.addMods(manager, Runnable { if (!disposed) refresh() })
    }

    fun checkUpdates(selectedOnly: Boolean) {
        if (disposed) return
        val profile = profile ?: return
        val versionId = versionId ?: return
        val manager = modManager ?: return
        val selectedMods = if (selectedOnly) {
            allRows.filter { it.selected }.map { it.localModFile }
        } else {
            emptyList()
        }
        host.checkUpdates(
            profile,
            versionId,
            manager,
            selectedOnly,
            selectedMods,
            Runnable { if (!disposed) refresh() }
        )
    }

    fun showInfo(row: ModRow) {
        if (!disposed) host.showModInfo(row.localModFile)
    }

    fun showRollback(row: ModRow) {
        if (!disposed) host.showRollback(row.localModFile, Runnable { if (!disposed) refresh() })
    }

    fun ensureRemoteInfo(row: ModRow) {
        if (disposed) return
        val local = row.localModFile
        if (row.remoteRequested || row.remoteIconUrl != null || !remotePending.add(local)) return
        updateAllRows { current ->
            if (current.localModFile === local) current.copy(remoteRequested = true) else current
        }
        CompletableFuture.runAsync {
            var found: RemoteMod? = null
            for (type in RemoteMod.Type.values()) {
                try {
                    val remoteVersion = type.getRemoteModRepository()
                        .getRemoteVersionByLocalFile(local, local.getFile())
                    if (remoteVersion.isPresent) {
                        val remoteMod = type.getRemoteModRepository().getModById(remoteVersion.get().getModid())
                        local.setRemoteVersion(remoteVersion.get())
                        found = remoteMod
                        break
                    }
                } catch (_: Throwable) {
                }
            }
            val result = found
            Schedulers.androidUIThread().execute {
                remotePending.remove(local)
                if (disposed) return@execute
                if (result != null) {
                    val title = result.getTitle()
                    val iconUrl = result.getIconUrl()
                    updateAllRows { current ->
                        if (current.localModFile === local) {
                            current.copy(remoteTitle = title, remoteIconUrl = iconUrl)
                        } else {
                            current
                        }
                    }
                }
            }
        }
    }

    fun dispose() {
        disposed = true
        generation++
        remotePending.clear()
    }

    private fun removeSelected() {
        if (disposed) return
        val manager = modManager ?: return
        val selected = allRows.filter { it.selected }.map { it.localModFile }
        try {
            manager.removeMods(*selected.toTypedArray())
            refresh()
        } catch (ignore: IOException) {
            // Fail to remove mods if the game is running or the mod is absent.
        }
    }

    private fun loadMods(modManager: ModManager) {
        this.modManager = modManager
        val requestGeneration = ++generation
        loading = true
        if (searching || searchText.isNotEmpty()) {
            searching = false
            searchText = ""
            fileFilter = null
        }
        CompletableFuture.supplyAsync(
            Supplier<List<LocalModFile>> {
                try {
                    synchronized(this@ModListController) {
                        modManager.refreshMods()
                        ArrayList(modManager.getMods())
                    }
                } catch (e: IOException) {
                    throw UncheckedIOException(e)
                }
            },
            Schedulers.defaultScheduler()
        ).whenCompleteAsync(
            BiConsumer<List<LocalModFile>, Throwable> { list, exception ->
                if (!disposed && requestGeneration == generation) {
                    loading = false
                    if (exception == null && list != null) {
                        allRows = list.map { toRow(it) }
                            .sortedBy { it.localModFile.getFileName().lowercase() }
                        rebuildVisible()
                    } else {
                        Logging.LOG.log(Level.SEVERE, "Failed to load local mod list", exception)
                    }
                    System.gc()
                }
            },
            Schedulers.androidUIThread()
        )
    }

    private fun cancelSearch() {
        if (searching) {
            clearSelection()
        }
        searching = false
        searchText = ""
        fileFilter = null
        rebuildVisible()
    }

    private fun clearSelection() {
        if (allRows.any { it.selected }) {
            allRows = allRows.map { if (it.selected) it.copy(selected = false) else it }
            rebuildVisible()
        }
    }

    private fun updateAllRows(transform: (ModRow) -> ModRow) {
        allRows = allRows.map(transform)
        rebuildVisible()
    }

    private fun rebuildVisible() {
        val filter = fileFilter
        items = if (filter == null) {
            allRows
        } else {
            allRows.filter { filter(it.localModFile.getFileName()) }
        }
    }

    private fun toRow(localModFile: LocalModFile): ModRow {
        val titleBuilder = StringBuilder(localModFile.getName())
        if (StringUtils.isNotBlank(localModFile.getVersion())) {
            titleBuilder.append(" ").append(localModFile.getVersion())
        }

        val messageBuilder = StringBuilder(localModFile.getFileName())
        if (StringUtils.isNotBlank(localModFile.getGameVersion())) {
            messageBuilder.append(", ")
                .append(AppEnv.getString("archive_game_version"))
                .append(": ")
                .append(localModFile.getGameVersion())
        }
        if (StringUtils.isNotBlank(localModFile.getAuthors())) {
            messageBuilder.append(", ")
                .append(AppEnv.getString("archive_author"))
                .append(": ")
                .append(localModFile.getAuthors())
        }

        val mod = ModTranslations.MOD.getModById(localModFile.getId())
        val loader = modLoaderName(localModFile.getModLoaderType())
        val tag = if (mod != null && LocaleUtils.isChinese(context)) {
            val pre = if (loader.isEmpty()) "" else "   "
            loader + pre + mod.getDisplayName()
        } else {
            loader
        }

        return ModRow(
            localModFile = localModFile,
            title = titleBuilder.toString(),
            subtitle = messageBuilder.toString(),
            tag = tag,
            active = localModFile.isActive(),
            selected = false,
            hasOldFiles = localModFile.getMod().getOldFiles().isNotEmpty()
        )
    }

    private fun modLoaderName(modLoaderType: ModLoaderType): String = when (modLoaderType) {
        ModLoaderType.FORGE -> AppEnv.getString("install_installer_forge")
        ModLoaderType.NEO_FORGED -> AppEnv.getString("install_installer_neoforge")
        ModLoaderType.FABRIC -> AppEnv.getString("install_installer_fabric")
        ModLoaderType.LITE_LOADER -> AppEnv.getString("install_installer_liteloader")
        ModLoaderType.QUILT -> AppEnv.getString("install_installer_quilt")
        else -> ""
    }
}

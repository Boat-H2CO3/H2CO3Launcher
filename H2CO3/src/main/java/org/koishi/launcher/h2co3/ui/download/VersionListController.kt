package org.koishi.launcher.h2co3.ui.download

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.setting.DownloadProviders
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.download.RemoteVersion
import org.koishi.launcher.h2co3core.download.game.GameRemoteVersion
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.util.Logging.LOG
import java.time.Instant
import java.util.Collections
import java.util.logging.Level

data class RemoteVersionItem(
    val version: RemoteVersion,
    val title: String,
    val tag: String,
    val date: String?,
    val wikiVisible: Boolean
)

/**
 * App-side actions for the game/installer version list page: opening the
 * installer page or returning the selected library version, formatting dates
 * and opening the Minecraft wiki.
 */
interface VersionListHost {
    fun onVersionSelected(version: RemoteVersion)

    fun formatDateTime(instant: Instant): String

    fun openWiki(release: Boolean, gameVersion: String)

    fun onEmptyVersions() {}

    fun isActive(): Boolean = true
}

/**
 * Shared state and loading behavior for the "install game version" tab and
 * the installer-library version chooser dialog. Reproduces release/snapshot/
 * historical filters, search-by-game-version (game page only), remote refresh,
 * failed refresh state, date/tag formatting and wiki links.
 */
class VersionListController(
    private val host: VersionListHost,
    private val libraryId: String,
    private val gameVersion: String,
    val showSearch: Boolean,
    private val emptyAsFailure: Boolean,
    filterBarByType: Boolean
) {
    var showTypeFilters by mutableStateOf(true)
        private set
    var checkRelease by mutableStateOf(true)
        private set
    var checkSnapshot by mutableStateOf(false)
        private set
    var checkOld by mutableStateOf(false)
        private set
    var search by mutableStateOf("")
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var items by mutableStateOf<List<RemoteVersionItem>>(emptyList())
        private set

    private var disposed = false

    init {
        if (filterBarByType) {
            showTypeFilters = DownloadProviders.getDownloadProvider()
                .getVersionListById(libraryId)
                .hasType()
        }
        refreshList()
    }

    fun setRelease(checked: Boolean) {
        if (disposed || checkRelease == checked) return
        checkRelease = checked
        refreshDisplayVersions()
    }

    fun setSnapshot(checked: Boolean) {
        if (disposed || checkSnapshot == checked) return
        checkSnapshot = checked
        refreshDisplayVersions()
    }

    fun setOld(checked: Boolean) {
        if (disposed || checkOld == checked) return
        checkOld = checked
        refreshDisplayVersions()
    }

    fun updateSearch(value: String) {
        if (disposed || search == value) return
        search = value
        refreshDisplayVersions()
    }

    fun selectVersion(version: RemoteVersion) {
        if (!disposed) host.onVersionSelected(version)
    }

    fun openWiki(version: RemoteVersion) {
        if (!disposed) {
            host.openWiki(version.versionType == RemoteVersion.Type.RELEASE, version.gameVersion)
        }
    }

    fun refreshList() {
        if (disposed) return
        loading = true
        failed = false
        items = emptyList()
        search = ""
        val versionList = DownloadProviders.getDownloadProvider().getVersionListById(libraryId)
        versionList.refreshAsync(gameVersion).whenComplete { _, exception ->
            if (disposed || !host.isActive()) return@whenComplete
            if (exception == null) {
                val remoteEmpty = versionList.getVersions(gameVersion).isEmpty()
                val loaded = loadVersions()
                Schedulers.androidUIThread().execute {
                    if (disposed || !host.isActive()) return@execute
                    if (emptyAsFailure && remoteEmpty) {
                        host.onEmptyVersions()
                        items = emptyList()
                        failed = true
                        loading = false
                    } else {
                        if (loaded.isEmpty() && !emptyAsFailure) {
                            checkRelease = true
                            checkSnapshot = true
                            checkOld = true
                            items = mapItems(loadVersions())
                        } else {
                            items = mapItems(loaded)
                        }
                        failed = false
                        loading = false
                    }
                }
            } else {
                LOG.log(Level.WARNING, "Failed to fetch versions list", exception)
                Schedulers.androidUIThread().execute {
                    if (disposed || !host.isActive()) return@execute
                    items = emptyList()
                    failed = true
                    loading = false
                }
            }
            System.gc()
        }
    }

    private fun refreshDisplayVersions() {
        if (disposed) return
        items = mapItems(loadVersions())
    }

    private fun loadVersions(): List<RemoteVersion> {
        val versions = DownloadProviders.getDownloadProvider()
            .getVersionListById(libraryId)
            .getVersions(gameVersion)
            .filter { version ->
                when (version.versionType) {
                    RemoteVersion.Type.RELEASE -> checkRelease
                    RemoteVersion.Type.SNAPSHOT -> checkSnapshot
                    RemoteVersion.Type.OLD -> checkOld
                    else -> true
                }
            }
            .filter { version -> !showSearch || version.gameVersion.contains(search) }
        val sorted = ArrayList(versions)
        Collections.sort(sorted)
        return sorted
    }

    private fun mapItems(versions: List<RemoteVersion>): List<RemoteVersionItem> {
        return versions.map { version ->
            val wikiVisible = version is GameRemoteVersion &&
                (version.versionType == RemoteVersion.Type.RELEASE ||
                    version.versionType == RemoteVersion.Type.SNAPSHOT)
            RemoteVersionItem(
                version = version,
                title = version.selfVersion,
                tag = tag(version),
                date = version.releaseDate?.let { host.formatDateTime(it) },
                wikiVisible = wikiVisible
            )
        }
    }

    private fun tag(version: RemoteVersion): String {
        if (version is GameRemoteVersion) {
            return when (version.versionType) {
                RemoteVersion.Type.RELEASE -> AppEnv.getString("version_game_release")
                RemoteVersion.Type.SNAPSHOT -> AppEnv.getString("version_game_snapshot")
                else -> AppEnv.getString("version_game_old")
            }
        }
        return version.gameVersion
    }

    fun dispose() {
        disposed = true
    }
}

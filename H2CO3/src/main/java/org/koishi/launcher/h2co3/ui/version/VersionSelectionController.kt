package org.koishi.launcher.h2co3.ui.version

import android.graphics.drawable.Drawable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.download.LibraryAnalyzer
import org.koishi.launcher.h2co3core.event.EventBus
import org.koishi.launcher.h2co3core.event.RefreshedVersionsEvent
import org.koishi.launcher.h2co3core.game.Version
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.function.Consumer
import java.util.function.Supplier
import java.util.logging.Level
import java.util.stream.Collectors

data class ProfileRow(
    val profile: Profile,
    val name: String,
    val path: String,
    val selected: Boolean
)

data class VersionRow(
    val profile: Profile,
    val version: String,
    val libraries: String,
    val tag: String?,
    val icon: Drawable?,
    val selected: Boolean,
    val modCount: Int? = null
)

/**
 * App-side actions for the version selection dialog: creating a profile and
 * deleting a version keep their legacy confirmation flows.
 */
interface VersionSelectionHost {
    fun addProfile(onClosed: () -> Unit)

    fun deleteVersion(profile: Profile, version: String)
}

/**
 * State and version loading for the Compose version selection dialog. Keeps the
 * legacy display-version ordering, library badges, modpack tag, mod count and
 * version icon behavior.
 */
class VersionSelectionController(
    private val host: VersionSelectionHost
) {
    var profiles by mutableStateOf<List<ProfileRow>>(emptyList())
        private set
    var versions by mutableStateOf<List<VersionRow>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set

    private var generation = 0
    private var disposed = false

    private val versionsListener = Consumer<RefreshedVersionsEvent> { event ->
        val source = event.source
        Schedulers.androidUIThread().execute {
            if (disposed) return@execute
            val profile = Profiles.getSelectedProfile() ?: return@execute
            if (profile.repository === source) loadVersions(profile)
        }
    }

    init {
        EventBus.EVENT_BUS.channel(RefreshedVersionsEvent::class.java).register(versionsListener)
    }

    fun refreshProfiles() {
        val selected = Profiles.getSelectedProfile()
        profiles = Profiles.getProfiles().map { profile ->
            ProfileRow(
                profile = profile,
                name = profile.name,
                path = profile.gameDir.absolutePath,
                selected = profile === selected
            )
        }
    }

    fun onSelectedProfileChanged(profile: Profile?) {
        if (disposed) return
        refreshProfiles()
        if (profile == null) {
            generation++
            versions = emptyList()
            loading = false
            return
        }
        if (profile.repository.isLoaded) {
            loadVersions(profile)
        } else {
            generation++
            versions = emptyList()
            refresh()
        }
    }

    fun onSelectedVersionChanged(selectedVersion: String?) {
        val selectedProfile = Profiles.getSelectedProfile() ?: return
        versions = versions.map { row ->
            row.copy(selected = row.profile === selectedProfile && row.version == selectedVersion)
        }
    }

    fun selectProfile(profile: Profile) {
        if (disposed || Profiles.getSelectedProfile() === profile) return
        Profiles.setSelectedProfile(profile)
        refreshProfiles()
    }

    fun deleteProfile(profile: Profile) {
        if (disposed) return
        Profiles.getProfiles().remove(profile)
        refreshProfiles()
    }

    fun selectVersion(row: VersionRow) {
        if (disposed) return
        row.profile.setSelectedVersion(row.version)
        versions = versions.map {
            it.copy(selected = it.profile === row.profile && it.version == row.version)
        }
    }

    fun deleteVersion(row: VersionRow) {
        if (disposed) return
        host.deleteVersion(row.profile, row.version)
    }

    fun addProfile() {
        if (disposed) return
        host.addProfile { if (!disposed) refreshProfiles() }
    }

    fun refresh() {
        if (disposed) return
        val profile = Profiles.getSelectedProfile() ?: return
        loading = true
        profile.repository.refreshVersionsAsync()
            .whenComplete(Schedulers.androidUIThread(), Task.FinalizedCallback { exception ->
                if (exception != null && !disposed && profile === Profiles.getSelectedProfile()) {
                    loading = false
                }
            })
            .start()
    }

    fun dispose() {
        disposed = true
        generation++
        EventBus.EVENT_BUS.channel(RefreshedVersionsEvent::class.java).unregister(versionsListener)
    }

    private fun loadVersions(profile: Profile) {
        if (disposed) return
        val request = ++generation
        loading = true
        CompletableFuture.supplyAsync(
            Supplier<List<VersionRow>> { buildRows(profile) },
            Schedulers.defaultScheduler()
        ).whenCompleteAsync(
            { rows, error ->
                if (disposed || request != generation || profile !== Profiles.getSelectedProfile()) {
                    return@whenCompleteAsync
                }
                if (error == null && rows != null) {
                    versions = rows
                    loadModCounts(profile, rows, request)
                } else {
                    versions = emptyList()
                    if (error != null) {
                        org.koishi.launcher.h2co3core.util.Logging.LOG.log(
                            Level.WARNING,
                            "Failed to load versions for " + profile.name,
                            error
                        )
                    }
                }
                loading = false
            },
            Schedulers.androidUIThread()
        )
    }

    private fun buildRows(profile: Profile): List<VersionRow> {
        val repository = profile.repository
        return repository.getDisplayVersions().use { stream ->
            stream.parallel().map { version -> buildRow(profile, version) }.collect(Collectors.toList())
        }
    }

    private fun buildRow(profile: Profile, version: Version): VersionRow {
        val repository = profile.repository
        val id = version.id
        val game = repository.getGameVersion(id)
        val libraries = StringBuilder(game.orElse(AppEnv.getString("message_unknown")))
        val analyzer = LibraryAnalyzer.analyze(
            repository.getResolvedPreservingPatchesVersion(id),
            game.orElse(null)
        )
        for (mark in analyzer) {
            val libraryId = mark.libraryId
            val libraryVersion = mark.libraryVersion
            if (libraryId == LibraryAnalyzer.LibraryType.MINECRAFT.getPatchId()) continue
            val key = "install_installer_" + libraryId.replace("-", "_")
            if (AppEnv.hasString(key)) {
                libraries.append(", ").append(AppEnv.getString(key))
                if (libraryVersion != null) {
                    libraries.append(": ").append(libraryVersion.replace(Regex("(?i)" + libraryId), ""))
                }
            }
        }

        var tag: String? = null
        try {
            val config = repository.readModpackConfiguration<Any>(id)
            if (config != null) tag = config.version
        } catch (e: IOException) {
            org.koishi.launcher.h2co3core.util.Logging.LOG.log(
                Level.WARNING,
                "Failed to read modpack configuration from " + id,
                e
            )
        } catch (e: RuntimeException) {
            org.koishi.launcher.h2co3core.util.Logging.LOG.log(
                Level.WARNING,
                "Failed to read modpack configuration from " + id,
                e
            )
        }

        return VersionRow(
            profile = profile,
            version = id,
            libraries = libraries.toString(),
            tag = tag,
            icon = repository.getVersionIconImage(id),
            selected = id == profile.getSelectedVersion()
        )
    }

    private fun loadModCounts(profile: Profile, rows: List<VersionRow>, request: Int) {
        rows.forEach { row ->
            CompletableFuture.supplyAsync(
                Supplier<Int> {
                    try {
                        profile.repository.getModManager(row.version).getMods().size
                    } catch (_: Throwable) {
                        0
                    }
                },
                Schedulers.defaultScheduler()
            ).whenCompleteAsync(
                { count, _ ->
                    if (disposed || request != generation) return@whenCompleteAsync
                    val modCount = count ?: 0
                    versions = versions.map {
                        if (it.profile === row.profile && it.version == row.version) {
                            it.copy(modCount = modCount)
                        } else {
                            it
                        }
                    }
                },
                Schedulers.androidUIThread()
            )
        }
    }
}

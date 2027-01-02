package org.koishi.launcher.h2co3.ui.download

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.mod.ModTranslations
import org.koishi.launcher.h2co3core.download.LibraryAnalyzer
import org.koishi.launcher.h2co3core.mod.ModLoaderType
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.mod.RemoteModRepository
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.SimpleMultimap
import org.koishi.launcher.h2co3core.util.versioning.VersionNumber
import java.util.ArrayList
import java.util.Collections
import java.util.Comparator
import java.util.HashMap
import java.util.concurrent.Callable
import java.util.stream.Collectors

data class GameVersionItem(
    val version: String,
    val label: String
)

/**
 * App-side actions for the add-on details page. Opening links and pushing the
 * legacy remote version list page stay in the application shell.
 */
interface RemoteModInfoHost {
    val isChinese: Boolean

    fun localizeCategory(categoryId: String): String

    fun openLink(url: String)

    fun openVersionList(gameVersion: String, versions: List<RemoteMod.Version>)
}

/**
 * State and loading behavior for the add-on details page: mod metadata,
 * localized title, dependency-free version grouping with recommended version
 * highlighting, installed-mod marker and screenshot loading.
 */
class RemoteModInfoController(
    private val host: RemoteModInfoHost,
    private val repository: RemoteModRepository,
    private val addon: RemoteMod
) {
    private val translations = ModTranslations.getTranslationsByRepositoryType(repository.type)
    private val translatedMod: ModTranslations.Mod? = translations.getModByCurseForgeId(addon.slug)

    val iconUrl: String? = addon.iconUrl
    val description: String = addon.description ?: ""
    val tag: String = addon.categories.joinToString("   ") { host.localizeCategory(it) }
    val showMcmod: Boolean = translatedMod != null
    val canOpenWebsite: Boolean = !addon.pageUrl.isNullOrBlank()

    var title by mutableStateOf(
        if (translatedMod != null && host.isChinese) translatedMod.displayName else addon.title
    )
        private set

    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    var versions by mutableStateOf<SimpleMultimap<String, RemoteMod.Version, List<RemoteMod.Version>>?>(null)
        private set
    var gameVersions by mutableStateOf<List<GameVersionItem>>(emptyList())
        private set
    var filter by mutableStateOf("")
        private set
    private var recommendedVersion: String? = null

    var screenshotsLoading by mutableStateOf(false)
        private set
    var screenshotsFailed by mutableStateOf(false)
        private set
    var screenshots by mutableStateOf<List<RemoteMod.Screenshot>>(emptyList())
        private set
    var screenshotsEmpty by mutableStateOf(false)
        private set

    private var versionsGeneration = 0
    private var screenshotsGeneration = 0
    private var disposed = false

    fun loadAll() {
        loadVersions()
        loadScreenshots()
    }

    fun updateFilter(value: String) {
        filter = value
        rebuildGameVersions()
    }

    fun reloadVersions() {
        loadVersions()
    }

    fun reloadScreenshots() {
        loadScreenshots()
    }

    fun selectGameVersion(version: String) {
        if (disposed) return
        val map = versions ?: return
        host.openVersionList(version, ArrayList(map.get(version)))
    }

    fun openMcmod() {
        val mod = translatedMod ?: return
        host.openLink(translations.getMcmodUrl(mod))
    }

    fun openWebsite() {
        if (canOpenWebsite) {
            host.openLink(addon.pageUrl)
        }
    }

    fun dispose() {
        disposed = true
        versionsGeneration++
        screenshotsGeneration++
    }

    private fun loadVersions() {
        if (disposed) return
        loading = true
        failed = false
        val request = ++versionsGeneration
        Task.supplyAsync(
            Callable {
                sortVersions(addon.data.loadVersions(repository))
            }
        ).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallbackWithResult<SimpleMultimap<String, RemoteMod.Version, List<RemoteMod.Version>>> { result, exception ->
                if (disposed || request != versionsGeneration) return@FinalizedCallbackWithResult
                loading = false
                if (exception == null && result != null) {
                    versions = result
                    rebuildGameVersions()
                    checkInstalled(request)
                } else {
                    failed = true
                }
            }
        ).start()
    }

    private fun rebuildGameVersions() {
        val map = versions ?: return
        val list = map.keys()
            .filter { it.contains(filter) }
            .sortedWith(Comparator { a, b -> VersionNumber.compare(b, a) })
            .toMutableList()
        val recommended = recommendedVersion
        if (recommended != null && list.remove(recommended)) {
            list.add(0, recommended)
        }
        val recommendLabel = AppEnv.getString("recommend_version")
        gameVersions = list.map { gameVersion ->
            val label = if (gameVersion.contains(recommendLabel)) {
                gameVersion
            } else {
                "Minecraft $gameVersion"
            }
            GameVersionItem(gameVersion, label)
        }
    }

    private fun sortVersions(
        stream: java.util.stream.Stream<RemoteMod.Version>
    ): SimpleMultimap<String, RemoteMod.Version, List<RemoteMod.Version>> {
        val classified = SimpleMultimap<String, RemoteMod.Version, List<RemoteMod.Version>>(
            { HashMap() },
            { ArrayList() }
        )
        stream.forEach { version ->
            for (gameVersion in version.gameVersions) {
                classified.put(gameVersion, version)
            }
        }
        for (gameVersion in classified.keys()) {
            Collections.sort(
                classified.get(gameVersion),
                Comparator<RemoteMod.Version> { a, b ->
                    b.datePublished.compareTo(a.datePublished)
                }
            )
        }
        val profile = Profiles.getSelectedProfile()
        val selectedVersion = profile?.selectedVersion
        if (profile != null && selectedVersion != null) {
            val analyzer = LibraryAnalyzer.analyze(
                profile.repository.getResolvedPreservingPatchesVersion(selectedVersion),
                selectedVersion
            )
            val modLoaders = analyzer.modLoaders
            val mcv = analyzer.getVersion(LibraryAnalyzer.LibraryType.MINECRAFT).orElse("")
            if (classified.keys().contains(mcv)) {
                val recommended = AppEnv.getString("recommend_version")
                classified.get(mcv).stream().filter { version ->
                    var matched = false
                    for (loader in version.loaders) {
                        if (modLoaders.contains(loader)) {
                            recommendedVersion = "$recommended: $mcv ${loader.name}"
                            matched = true
                            break
                        }
                    }
                    matched
                }.forEach { version ->
                    classified.put(recommendedVersion, version)
                }
            }
        }
        return classified
    }

    private fun checkInstalled(request: Int) {
        val addonTitle = addon.title
        val addonModId = addon.modID
        Task.supplyAsync(
            Callable<RemoteMod.Version?> {
                val profile = Profiles.getSelectedProfile()
                val selectedVersion = Profiles.getSelectedVersion()
                if (profile == null || selectedVersion == null) {
                    null
                } else {
                    val remoteName = addonTitle.replace(" ", "").lowercase()
                    val modFiles = profile.repository.getModManager(selectedVersion).mods
                        .parallelStream()
                        .filter { localModFile ->
                            val localName = localModFile.name.replace(" ", "").lowercase()
                            remoteName.contains(localName)
                        }
                        .collect(Collectors.toList())
                    var found: RemoteMod.Version? = null
                    for (localModFile in modFiles) {
                        try {
                            val remoteVersion = repository.getRemoteVersionByLocalFile(
                                localModFile,
                                localModFile.file
                            )
                            if (remoteVersion.isPresent && addonModId == remoteVersion.get().modid) {
                                found = remoteVersion.get()
                                break
                            }
                        } catch (_: Throwable) {
                        }
                    }
                    found
                }
            }
        ).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallbackWithResult<RemoteMod.Version?> { result, exception ->
                if (disposed || request != versionsGeneration) return@FinalizedCallbackWithResult
                if (exception == null && result != null) {
                    val prefix = "[" + AppEnv.getString("installed") + "] "
                    if (!title.startsWith(prefix)) {
                        title = prefix + title
                    }
                }
            }
        ).start()
    }

    private fun loadScreenshots() {
        if (disposed) return
        screenshotsLoading = true
        screenshotsFailed = false
        screenshotsEmpty = false
        val request = ++screenshotsGeneration
        Task.supplyAsync(
            Callable {
                addon.data.loadScreenshots(repository)
            }
        ).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallbackWithResult<List<RemoteMod.Screenshot>> { result, exception ->
                if (disposed || request != screenshotsGeneration) return@FinalizedCallbackWithResult
                screenshotsLoading = false
                if (exception == null && result != null) {
                    screenshots = result
                    screenshotsEmpty = result.isEmpty()
                } else {
                    screenshotsFailed = true
                }
            }
        ).start()
    }
}

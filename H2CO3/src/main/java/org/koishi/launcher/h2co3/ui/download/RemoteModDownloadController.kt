package org.koishi.launcher.h2co3.ui.download

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.mod.ModTranslations
import org.koishi.launcher.h2co3core.mod.ModLoaderType
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.mod.RemoteModRepository
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.ArrayList
import java.util.EnumMap
import java.util.Locale
import java.util.concurrent.Callable

data class DependencyItem(
    val mod: RemoteMod,
    val title: String
)

data class DependencyGroup(
    val type: RemoteMod.DependencyType,
    val label: String,
    val items: List<DependencyItem>
)

/**
 * App-side actions for the remote version details page: dependency navigation,
 * download/save-as on the previous version list page, and back navigation.
 */
interface RemoteModDownloadHost {
    val isChinese: Boolean

    fun openAddon(mod: RemoteMod)

    fun download(file: RemoteMod.Version)

    fun saveAs(file: RemoteMod.Version)

    fun back()
}

/**
 * State and dependency loading behavior for the remote add-on version details
 * page before downloading, including release tags, dependency groups and
 * localized dependency names.
 */
class RemoteModDownloadController(
    private val host: RemoteModDownloadHost,
    private val repository: RemoteModRepository,
    private val modVersion: RemoteMod.Version
) {
    private val translations = ModTranslations.getTranslationsByRepositoryType(repository.type)

    val name: String = modVersion.name
    val tag: String = buildTag(modVersion)
    val date: String = FORMATTER.format(modVersion.datePublished)

    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var groups by mutableStateOf<List<DependencyGroup>>(emptyList())
        private set

    private var generation = 0
    private var disposed = false

    fun loadDependencies() {
        if (disposed) return
        loading = true
        failed = false
        errorMessage = null
        val request = ++generation
        Task.supplyAsync(
            Callable {
                val dependencies = EnumMap<RemoteMod.DependencyType, List<RemoteMod>>(RemoteMod.DependencyType::class.java)
                for (dependency in modVersion.dependencies) {
                    if (dependency.type == RemoteMod.DependencyType.INCOMPATIBLE ||
                        dependency.type == RemoteMod.DependencyType.BROKEN
                    ) {
                        continue
                    }
                    val existing = dependencies[dependency.type]
                    if (existing == null) {
                        val created = ArrayList<RemoteMod>()
                        created.add(dependency.load())
                        dependencies[dependency.type] = created
                    } else {
                        (existing as MutableList<RemoteMod>).add(dependency.load())
                    }
                }
                dependencies
            }
        ).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallbackWithResult<EnumMap<RemoteMod.DependencyType, List<RemoteMod>>> { result, exception ->
                if (disposed || request != generation) return@FinalizedCallbackWithResult
                loading = false
                if (exception == null && result != null) {
                    groups = buildGroups(result)
                } else {
                    failed = true
                    errorMessage = AppEnv.getString("download_failed_refresh")
                }
            }
        ).start()
    }

    fun selectDependency(mod: RemoteMod) {
        if (!disposed) host.openAddon(mod)
    }

    fun download() {
        if (!disposed) host.download(modVersion)
    }

    fun saveAs() {
        if (!disposed) host.saveAs(modVersion)
    }

    fun cancel() {
        if (!disposed) host.back()
    }

    fun dispose() {
        disposed = true
        generation++
    }

    private fun buildGroups(
        dependencies: EnumMap<RemoteMod.DependencyType, List<RemoteMod>>
    ): List<DependencyGroup> {
        return dependencies.keys.map { type ->
            val items = dependencies[type].orEmpty().map { mod ->
                DependencyItem(
                    mod = mod,
                    title = AppEnv.getString("mods_dependency") + ": " + localizedTitle(mod)
                )
            }
            DependencyGroup(type, AppEnv.getString(dependencyLabelKey(type)), items)
        }
    }

    private fun localizedTitle(mod: RemoteMod): String {
        val translated = translations.getModByCurseForgeId(mod.slug)
        return if (translated != null && host.isChinese) translated.displayName else mod.title
    }

    private fun dependencyLabelKey(type: RemoteMod.DependencyType): String {
        return when (type) {
            RemoteMod.DependencyType.EMBEDDED -> "mods_dependency_embedded"
            RemoteMod.DependencyType.OPTIONAL -> "mods_dependency_optional"
            RemoteMod.DependencyType.REQUIRED -> "mods_dependency_required"
            RemoteMod.DependencyType.TOOL -> "mods_dependency_tool"
            RemoteMod.DependencyType.INCLUDE -> "mods_dependency_include"
            RemoteMod.DependencyType.INCOMPATIBLE -> "mods_dependency_incompatible"
            RemoteMod.DependencyType.BROKEN -> "mods_dependency_broken"
        }
    }

    private fun buildTag(version: RemoteMod.Version): String {
        val builder = StringBuilder()
        when (version.versionType) {
            RemoteMod.VersionType.Beta, RemoteMod.VersionType.Alpha ->
                builder.append(AppEnv.getString("version_game_snapshot"))
            else ->
                builder.append(AppEnv.getString("version_game_release"))
        }
        for (loader in version.loaders) {
            val key = when (loader) {
                ModLoaderType.FORGE -> "install_installer_forge"
                ModLoaderType.NEO_FORGED -> "install_installer_neoforge"
                ModLoaderType.FABRIC -> "install_installer_fabric"
                ModLoaderType.LITE_LOADER -> "install_installer_liteloader"
                ModLoaderType.QUILT -> "install_installer_quilt"
                else -> null
            }
            if (key != null) {
                builder.append("   ").append(AppEnv.getString(key))
            }
        }
        return builder.toString()
    }

    companion object {
        @JvmField
        val FORMATTER: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.FULL)
            .withLocale(Locale.getDefault())
            .withZone(ZoneId.systemDefault())
    }
}

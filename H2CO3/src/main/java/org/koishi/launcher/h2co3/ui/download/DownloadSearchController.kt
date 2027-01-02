package org.koishi.launcher.h2co3.ui.download

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.game.LocalizedRemoteModRepository
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.mod.ModTranslations
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.mod.RemoteModRepository
import org.koishi.launcher.h2co3core.mod.curse.CurseForgeRemoteModRepository
import org.koishi.launcher.h2co3core.mod.modrinth.ModrinthRemoteModRepository
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.task.TaskExecutor
import java.util.concurrent.Callable
import java.util.concurrent.CompletableFuture
import java.util.function.Supplier
import java.util.stream.Collectors

enum class DownloadKind {
    MODPACK,
    MOD,
    RESOURCE_PACK,
    SHADER_PACK,
    WORLD
}

data class CategoryOption(
    val indent: Int,
    val category: RemoteModRepository.Category?,
    val label: String
)

data class DownloadItem(
    val mod: RemoteMod,
    val title: String,
    val tag: String,
    val description: String,
    val iconUrl: String?,
    val installed: Boolean = false
)

/**
 * App-side actions for the download search page. Opening the add-on details
 * page, installing a modpack, opening local files and localized category names
 * stay in the application shell.
 */
interface DownloadSearchHost {
    val isChinese: Boolean

    fun localizeCategory(categoryId: String, modrinth: Boolean): String

    fun openAddon(mod: RemoteMod)

    fun installModpack()
}

/**
 * State and search behavior for the download search/list page. Reproduces the
 * legacy base page and its mod/modpack/resource-pack/shader-pack/world
 * subclasses: download source selection, game version/category/sort selectors,
 * paged remote search, installed-mod markers and modpack install action.
 */
class DownloadSearchController(
    private val host: DownloadSearchHost,
    val kind: DownloadKind
) {
    val supportChinese = kind == DownloadKind.MODPACK || kind == DownloadKind.MOD
    val showInstallModpack = kind == DownloadKind.MODPACK

    private val curseforgeLabel = AppEnv.getString("mods_curseforge")
    private val modrinthLabel = AppEnv.getString("mods_modrinth")

    var sources by mutableStateOf<List<String>>(emptyList())
        private set
    var selectedSourceIndex by mutableStateOf(-1)
        private set
    val gameVersions: List<String> = RemoteModRepository.DEFAULT_GAME_VERSIONS.toList()
    var selectedGameVersionIndex by mutableStateOf(0)
        private set
    var categories by mutableStateOf(
        listOf(CategoryOption(0, null, AppEnv.getString("curse_category_0")))
    )
        private set
    var selectedCategoryIndex by mutableStateOf(0)
        private set
    val sortTypes: List<RemoteModRepository.SortType> = RemoteModRepository.SortType.values().toList()
    val sortLabels: List<String> = listOf(
        AppEnv.getString("curse_sort_popularity"),
        AppEnv.getString("curse_sort_name"),
        AppEnv.getString("curse_sort_date_created"),
        AppEnv.getString("curse_sort_last_updated"),
        AppEnv.getString("curse_sort_author"),
        AppEnv.getString("curse_sort_total_downloads")
    )
    var selectedSortIndex by mutableStateOf(0)
        private set

    var nameFilter by mutableStateOf("")
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var results by mutableStateOf<List<DownloadItem>>(emptyList())
        private set
    var pageOffset by mutableStateOf(0)
        private set
    var pageCount by mutableStateOf(-1)
        private set
    var pageLabel by mutableStateOf(formatPageLabel(0, -1))
        private set

    lateinit var currentRepository: RemoteModRepository
        private set
    var profileVersion: Profile.ProfileVersion? = null

    private var executor: TaskExecutor? = null
    private var searchGeneration = 0
    private var installedGeneration = 0
    private var disposed = false
    private var retryParams: SearchParams? = null

    private data class SearchParams(
        val gameVersion: String,
        val category: RemoteModRepository.Category?,
        val pageOffset: Int,
        val nameFilter: String,
        val sortType: RemoteModRepository.SortType
    )

    init {
        if (kind != DownloadKind.WORLD) {
            sources = listOf(curseforgeLabel, modrinthLabel)
            selectedSourceIndex = if (CurseForgeRemoteModRepository.isAvailable()) 0 else 1
        }
        currentRepository = createRepository()
        refreshCategories(false)
        searchFromUi(resetPage = true)
    }

    fun selectSource(index: Int) {
        if (disposed || index == selectedSourceIndex || index !in sources.indices) return
        selectedSourceIndex = index
        currentRepository = createRepository()
        refreshCategories(true)
    }

    fun selectGameVersion(index: Int) {
        if (index in gameVersions.indices) selectedGameVersionIndex = index
    }

    fun selectCategory(index: Int) {
        if (index in categories.indices) selectedCategoryIndex = index
    }

    fun selectSort(index: Int) {
        if (index in sortTypes.indices) selectedSortIndex = index
    }

    fun searchFromUi(resetPage: Boolean = false) {
        if (resetPage) updatePageOffset(0)
        val params = SearchParams(
            gameVersion = gameVersions[selectedGameVersionIndex],
            category = categories[selectedCategoryIndex].category,
            pageOffset = pageOffset,
            nameFilter = nameFilter,
            sortType = sortTypes[selectedSortIndex]
        )
        performSearch(params)
    }

    fun retry() {
        val params = retryParams ?: return
        performSearch(params)
    }

    fun previousPage() {
        if (pageOffset > 0) {
            updatePageOffset(pageOffset - 1)
            searchFromUi()
        }
    }

    fun nextPage() {
        if (pageCount > 1 && pageOffset < pageCount - 1) {
            updatePageOffset(pageOffset + 1)
            searchFromUi()
        }
    }

    fun firstPage() {
        if (pageCount != 0 && pageCount != -1) {
            updatePageOffset(0)
            searchFromUi()
        }
    }

    fun lastPage() {
        if (pageCount != 0 && pageCount != -1) {
            updatePageOffset(pageCount - 1)
            searchFromUi()
        }
    }

    fun openAddon(mod: RemoteMod) {
        if (!disposed) host.openAddon(mod)
    }

    fun localizeCategory(categoryId: String): String {
        return host.localizeCategory(categoryId, isModrinthSource())
    }

    fun installModpack() {
        if (!disposed) host.installModpack()
    }

    fun dispose() {
        disposed = true
        searchGeneration++
        installedGeneration++
        if (executor?.isCancelled == false) {
            executor?.cancel()
        }
    }

    private fun updatePageOffset(offset: Int) {
        pageOffset = offset
        pageLabel = formatPageLabel(pageOffset, pageCount)
    }

    private fun formatPageLabel(offset: Int, count: Int): String {
        return AppEnv.getString(
            "search_page_n",
            offset + 1,
            if (count == -1) "-" else count.toString()
        )
    }

    private fun isModrinthSource(): Boolean {
        return kind != DownloadKind.WORLD &&
            sources.getOrNull(selectedSourceIndex) == modrinthLabel
    }

    private fun createRepository(): RemoteModRepository {
        if (kind == DownloadKind.WORLD) {
            return CurseForgeRemoteModRepository.WORLDS
        }
        val modrinth = isModrinthSource()
        return object : LocalizedRemoteModRepository() {
            override fun getBackedRemoteModRepository(): RemoteModRepository {
                return when (kind) {
                    DownloadKind.MODPACK -> if (modrinth) {
                        ModrinthRemoteModRepository.MODPACKS
                    } else {
                        CurseForgeRemoteModRepository.MODPACKS
                    }
                    DownloadKind.MOD -> if (modrinth) {
                        ModrinthRemoteModRepository.MODS
                    } else {
                        CurseForgeRemoteModRepository.MODS
                    }
                    DownloadKind.RESOURCE_PACK -> if (modrinth) {
                        ModrinthRemoteModRepository.RESOURCE_PACKS
                    } else {
                        CurseForgeRemoteModRepository.RESOURCE_PACKS
                    }
                    DownloadKind.SHADER_PACK -> if (modrinth) {
                        ModrinthRemoteModRepository.SHADER_PACKS
                    } else {
                        CurseForgeRemoteModRepository.SHADER_PACKS
                    }
                    DownloadKind.WORLD -> CurseForgeRemoteModRepository.WORLDS
                }
            }

            override fun getBackedRemoteModRepositorySortOrder(): RemoteModRepository.SortType {
                return if (modrinth) {
                    RemoteModRepository.SortType.NAME
                } else {
                    RemoteModRepository.SortType.POPULARITY
                }
            }

            override fun getType(): RemoteModRepository.Type {
                return if (kind == DownloadKind.MODPACK) {
                    RemoteModRepository.Type.MODPACK
                } else {
                    RemoteModRepository.Type.MOD
                }
            }
        }
    }

    private fun refreshCategories(searchAfter: Boolean) {
        if (disposed) return
        val repository = currentRepository
        Task.supplyAsync(
            Callable {
                repository.getCategories().use { stream ->
                    stream.collect(Collectors.toList())
                }
            }
        ).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallbackWithResult<List<RemoteModRepository.Category>> { categoriesList, exception ->
                if (disposed || repository !== currentRepository) return@FinalizedCallbackWithResult
                if (exception == null && categoriesList != null) {
                    val result = ArrayList<CategoryOption>()
                    result.add(CategoryOption(0, null, AppEnv.getString("curse_category_0")))
                    for (category in categoriesList) {
                        resolveCategory(category, 0, result)
                    }
                    categories = result
                    selectedCategoryIndex = 0
                }
                if (searchAfter) searchFromUi()
            }
        ).start()
    }

    private fun resolveCategory(
        category: RemoteModRepository.Category,
        indent: Int,
        result: MutableList<CategoryOption>
    ) {
        val label = " ".repeat(indent * 4) +
            host.localizeCategory(category.id, isModrinthSource())
        result.add(CategoryOption(indent, category, label))
        for (subcategory in category.subcategories) {
            resolveCategory(subcategory, indent + 1, result)
        }
    }

    private fun performSearch(params: SearchParams) {
        if (disposed) return
        retryParams = null
        loading = true
        failed = false
        if (executor?.isCancelled == false) {
            executor?.cancel()
        }
        val repository = currentRepository
        val request = ++searchGeneration
        val task = Task.supplyAsync(
            Callable {
                repository.search(
                    params.gameVersion,
                    params.category,
                    params.pageOffset,
                    50,
                    params.nameFilter,
                    params.sortType,
                    RemoteModRepository.SortOrder.DESC
                )
            }
        ).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallbackWithResult<RemoteModRepository.SearchResult> { result, exception ->
                if (disposed || request != searchGeneration) return@FinalizedCallbackWithResult
                loading = false
                if (exception == null && result != null) {
                    pageCount = result.totalPages
                    pageLabel = formatPageLabel(pageOffset, pageCount)
                    val mods = result.results.use { stream -> stream.collect(Collectors.toList()) }
                    results = mods.map { buildItem(it, repository) }
                    if (kind == DownloadKind.MOD) {
                        loadInstalledModIds(repository, request)
                    }
                } else {
                    failed = true
                    pageCount = -1
                    pageLabel = formatPageLabel(pageOffset, pageCount)
                    retryParams = params
                }
            }
        )
        executor = task.executor(true)
    }

    private fun buildItem(mod: RemoteMod, repository: RemoteModRepository): DownloadItem {
        val translations = ModTranslations.getTranslationsByRepositoryType(repository.type)
        val translated = translations.getModByCurseForgeId(mod.slug)
        val title = if (translated != null && host.isChinese) translated.displayName else mod.title
        val modrinth = isModrinthSource()
        val tag = mod.categories.joinToString("   ") { host.localizeCategory(it, modrinth) }
        return DownloadItem(
            mod = mod,
            title = title,
            tag = tag,
            description = mod.description ?: "",
            iconUrl = mod.iconUrl
        )
    }

    private fun loadInstalledModIds(repository: RemoteModRepository, request: Int) {
        val pv = profileVersion
        val profile = pv?.profile ?: Profiles.getSelectedProfile() ?: return
        val version = pv?.version ?: profile.selectedVersion ?: return
        val generation = ++installedGeneration
        CompletableFuture.supplyAsync(
            Supplier<Set<String>> {
                val ids = HashSet<String>()
                try {
                    val modManager = profile.repository.getModManager(version)
                    for (localModFile in modManager.mods) {
                        try {
                            val remoteVersion = repository.getRemoteVersionByLocalFile(
                                localModFile,
                                localModFile.file
                            )
                            if (remoteVersion.isPresent) {
                                ids.add(remoteVersion.get().modid)
                            }
                        } catch (_: Throwable) {
                        }
                    }
                } catch (_: Throwable) {
                }
                ids
            },
            Schedulers.defaultScheduler()
        ).whenCompleteAsync(
            { ids, _ ->
                if (disposed || request != searchGeneration || generation != installedGeneration) {
                    return@whenCompleteAsync
                }
                if (ids == null) return@whenCompleteAsync
                val installedPrefix = "[" + AppEnv.getString("installed") + "] "
                results = results.map { item ->
                    if (!item.installed && ids.contains(item.mod.modID)) {
                        item.copy(installed = true, title = installedPrefix + item.title)
                    } else {
                        item
                    }
                }
            },
            Schedulers.androidUIThread()
        )
    }
}

package org.koishi.launcher.h2co3.navigation

import kotlinx.serialization.Serializable
import org.koishi.launcher.h2co3.ui.download.DownloadKind

/**
 * Sub-tab graphs for the DOWNLOAD domain (6 sub-tabs, each an independent
 * nested graph so Navigation Compose keeps a separate temporary back stack).
 */
@Serializable
sealed interface DownloadTabGraph {
    @Serializable data object Install : DownloadTabGraph
    @Serializable data object Modpack : DownloadTabGraph
    @Serializable data object Mod : DownloadTabGraph
    @Serializable data object ResourcePack : DownloadTabGraph
    @Serializable data object World : DownloadTabGraph
    @Serializable data object ShaderPack : DownloadTabGraph
}

@Serializable
sealed interface DownloadLeaf {
    @Serializable data object InstallRoot : DownloadLeaf
    @Serializable data object ModpackRoot : DownloadLeaf
    @Serializable data object ModRoot : DownloadLeaf
    @Serializable data object ResourcePackRoot : DownloadLeaf
    @Serializable data object WorldRoot : DownloadLeaf
    @Serializable data object ShaderPackRoot : DownloadLeaf
}

@Serializable
sealed interface DownloadTempRoute {
    @Serializable data class Installers(val key: String) : DownloadTempRoute
    @Serializable data class InstallerVersion(val key: String) : DownloadTempRoute
    @Serializable data class ModInfo(val key: String) : DownloadTempRoute
    @Serializable data class ModVersion(val key: String) : DownloadTempRoute
    @Serializable data class ModDownload(val key: String) : DownloadTempRoute
    @Serializable data class ModpackSelection(val key: String) : DownloadTempRoute
    @Serializable data class ModpackInstall(val key: String) : DownloadTempRoute
}

object DownloadRouteIndex {
    const val TAB_COUNT = 6

    val rootRouteNames: Set<String> = setOf(
        DownloadLeaf.InstallRoot::class.qualifiedName.orEmpty(),
        DownloadLeaf.ModpackRoot::class.qualifiedName.orEmpty(),
        DownloadLeaf.ModRoot::class.qualifiedName.orEmpty(),
        DownloadLeaf.ResourcePackRoot::class.qualifiedName.orEmpty(),
        DownloadLeaf.WorldRoot::class.qualifiedName.orEmpty(),
        DownloadLeaf.ShaderPackRoot::class.qualifiedName.orEmpty()
    )

    val tempRouteNames: Set<String> = setOf(
        DownloadTempRoute.Installers::class.qualifiedName.orEmpty(),
        DownloadTempRoute.InstallerVersion::class.qualifiedName.orEmpty(),
        DownloadTempRoute.ModInfo::class.qualifiedName.orEmpty(),
        DownloadTempRoute.ModVersion::class.qualifiedName.orEmpty(),
        DownloadTempRoute.ModDownload::class.qualifiedName.orEmpty(),
        DownloadTempRoute.ModpackSelection::class.qualifiedName.orEmpty(),
        DownloadTempRoute.ModpackInstall::class.qualifiedName.orEmpty()
    )

    fun graphForIndex(index: Int): DownloadTabGraph = when (index) {
        0 -> DownloadTabGraph.Install
        1 -> DownloadTabGraph.Modpack
        2 -> DownloadTabGraph.Mod
        3 -> DownloadTabGraph.ResourcePack
        4 -> DownloadTabGraph.World
        else -> DownloadTabGraph.ShaderPack
    }

    fun rootForIndex(index: Int): DownloadLeaf = when (index) {
        0 -> DownloadLeaf.InstallRoot
        1 -> DownloadLeaf.ModpackRoot
        2 -> DownloadLeaf.ModRoot
        3 -> DownloadLeaf.ResourcePackRoot
        4 -> DownloadLeaf.WorldRoot
        else -> DownloadLeaf.ShaderPackRoot
    }

    /** Same mapping as legacy DownloadTabHost.downloadKindForTab. */
    fun downloadKindForTab(tab: Int): DownloadKind = when (tab) {
        1 -> DownloadKind.MODPACK
        2 -> DownloadKind.MOD
        3 -> DownloadKind.RESOURCE_PACK
        4 -> DownloadKind.WORLD
        else -> DownloadKind.SHADER_PACK
    }

    fun subTabIndexForRootRoute(routeName: String?): Int? {
        if (routeName == null) return null
        return when (routeName) {
            DownloadLeaf.InstallRoot::class.qualifiedName -> 0
            DownloadLeaf.ModpackRoot::class.qualifiedName -> 1
            DownloadLeaf.ModRoot::class.qualifiedName -> 2
            DownloadLeaf.ResourcePackRoot::class.qualifiedName -> 3
            DownloadLeaf.WorldRoot::class.qualifiedName -> 4
            DownloadLeaf.ShaderPackRoot::class.qualifiedName -> 5
            else -> null
        }
    }

    fun isRootRoute(routeName: String?): Boolean = routeName != null && routeName in rootRouteNames

    fun isTempRoute(routeName: String?): Boolean = routeName != null && routeName in tempRouteNames

    fun groupForSubTab(index: Int): String = "download_temp_tab_$index"

    fun allGroups(): List<String> = (0 until TAB_COUNT).map { groupForSubTab(it) }
}

package org.koishi.launcher.h2co3.navigation

import kotlinx.serialization.Serializable

/**
 * Sub-tab graphs for the MANAGE domain. Each sub-tab owns an independent nested
 * navigation graph so Navigation Compose saveState/restoreState keeps its own
 * temporary-page back stack when switching sub-tabs.
 */
@Serializable
sealed interface ManageTabGraph {
    @Serializable data object Overview : ManageTabGraph
    @Serializable data object Setting : ManageTabGraph
    @Serializable data object Install : ManageTabGraph
    @Serializable data object Mod : ManageTabGraph
    @Serializable data object World : ManageTabGraph
}

/**
 * Root leaf destinations (unique types per sub-tab, avoiding duplicate route
 * names across nested graphs).
 */
@Serializable
sealed interface ManageLeaf {
    @Serializable data object OverviewRoot : ManageLeaf
    @Serializable data object SettingRoot : ManageLeaf
    @Serializable data object InstallRoot : ManageLeaf
    @Serializable data object ModRoot : ManageLeaf
    @Serializable data object WorldRoot : ManageLeaf
}

/**
 * Temporary pages pushed inside a sub-tab branch. Declared flat at the domain
 * NavHost level so every route pattern is globally unique; non-serializable
 * controllers/arguments are carried via [key] in RoutePayloadRegistry.
 */
@Serializable
sealed interface ManageTempRoute {
    @Serializable data class WorldInfo(val key: String) : ManageTempRoute
    @Serializable data class Datapacks(val key: String) : ManageTempRoute
    @Serializable data class ModpackTypeSelection(val key: String) : ManageTempRoute
    @Serializable data class ModpackInfo(val key: String) : ManageTempRoute
    @Serializable data class ModpackFileSelection(val key: String) : ManageTempRoute
    @Serializable data class ModUpdates(val key: String) : ManageTempRoute
    @Serializable data class InstallerVersion(val key: String) : ManageTempRoute
    @Serializable data class ModpackSelection(val key: String) : ManageTempRoute
    @Serializable data class ModpackInstall(val key: String) : ManageTempRoute
}

object ManageRouteIndex {
    const val TAB_COUNT = 5

    val rootRouteNames: Set<String> = setOf(
        ManageLeaf.OverviewRoot::class.qualifiedName.orEmpty(),
        ManageLeaf.SettingRoot::class.qualifiedName.orEmpty(),
        ManageLeaf.InstallRoot::class.qualifiedName.orEmpty(),
        ManageLeaf.ModRoot::class.qualifiedName.orEmpty(),
        ManageLeaf.WorldRoot::class.qualifiedName.orEmpty()
    )

    val tempRouteNames: Set<String> = setOf(
        ManageTempRoute.WorldInfo::class.qualifiedName.orEmpty(),
        ManageTempRoute.Datapacks::class.qualifiedName.orEmpty(),
        ManageTempRoute.ModpackTypeSelection::class.qualifiedName.orEmpty(),
        ManageTempRoute.ModpackInfo::class.qualifiedName.orEmpty(),
        ManageTempRoute.ModpackFileSelection::class.qualifiedName.orEmpty(),
        ManageTempRoute.ModUpdates::class.qualifiedName.orEmpty(),
        ManageTempRoute.InstallerVersion::class.qualifiedName.orEmpty(),
        ManageTempRoute.ModpackSelection::class.qualifiedName.orEmpty(),
        ManageTempRoute.ModpackInstall::class.qualifiedName.orEmpty()
    )

    fun graphForIndex(index: Int): ManageTabGraph = when (index) {
        0 -> ManageTabGraph.Overview
        1 -> ManageTabGraph.Setting
        2 -> ManageTabGraph.Install
        3 -> ManageTabGraph.Mod
        else -> ManageTabGraph.World
    }

    fun rootForIndex(index: Int): ManageLeaf = when (index) {
        0 -> ManageLeaf.OverviewRoot
        1 -> ManageLeaf.SettingRoot
        2 -> ManageLeaf.InstallRoot
        3 -> ManageLeaf.ModRoot
        else -> ManageLeaf.WorldRoot
    }

    fun subTabIndexForRootRoute(routeName: String?): Int? {
        if (routeName == null) return null
        return when (routeName) {
            ManageLeaf.OverviewRoot::class.qualifiedName -> 0
            ManageLeaf.SettingRoot::class.qualifiedName -> 1
            ManageLeaf.InstallRoot::class.qualifiedName -> 2
            ManageLeaf.ModRoot::class.qualifiedName -> 3
            ManageLeaf.WorldRoot::class.qualifiedName -> 4
            else -> null
        }
    }

    fun isRootRoute(routeName: String?): Boolean = routeName != null && routeName in rootRouteNames

    fun isTempRoute(routeName: String?): Boolean = routeName != null && routeName in tempRouteNames

    fun groupForSubTab(index: Int): String = "manage_temp_tab_$index"

    fun allGroups(): List<String> = (0 until TAB_COUNT).map { groupForSubTab(it) }

    fun indexForLegacyPageId(pageId: Int): Int? = when (pageId) {
        15000 -> 0
        15001 -> 1
        15002 -> 2
        15003 -> 3
        15004 -> 4
        else -> null
    }
}

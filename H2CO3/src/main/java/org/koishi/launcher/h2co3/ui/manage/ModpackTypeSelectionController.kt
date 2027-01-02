package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3.util.AppEnv

class ModpackTypeSelectionController(
    private val host: ModpackTypeSelectionHost
) {
    val options: List<ModpackTypeOption> = listOf(
        ModpackTypeOption(
            key = ModpackTypeSelectionHost.TYPE_MCBBS,
            title = AppEnv.getString("modpack_type_mcbbs"),
            subtitle = AppEnv.getString("modpack_type_mcbbs_export")
        ) { host.openModpackInfo(ModpackTypeSelectionHost.TYPE_MCBBS) },
        ModpackTypeOption(
            key = ModpackTypeSelectionHost.TYPE_MULTIMC,
            title = AppEnv.getString("modpack_type_multimc"),
            subtitle = AppEnv.getString("modpack_type_multimc_export")
        ) { host.openModpackInfo(ModpackTypeSelectionHost.TYPE_MULTIMC) },
        ModpackTypeOption(
            key = ModpackTypeSelectionHost.TYPE_SERVER,
            title = AppEnv.getString("modpack_type_server"),
            subtitle = AppEnv.getString("modpack_type_server_export")
        ) { host.openModpackInfo(ModpackTypeSelectionHost.TYPE_SERVER) }
    )
}

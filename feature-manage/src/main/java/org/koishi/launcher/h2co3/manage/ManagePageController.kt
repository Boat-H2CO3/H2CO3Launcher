package org.koishi.launcher.h2co3.manage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.feature.manage.R
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.util.AppEnv

data class ManageAction(
    val key: String,
    val iconRes: Int,
    val label: String,
    val onClick: () -> Unit
)

class ManagePageController(
    private val host: ManagePageHost
) {
    var canUpdate by mutableStateOf(false)
        private set
    var shakeTrigger by mutableStateOf(0)
        private set

    private var profile: Profile? = null
    private var version: String? = null

    val leftActions: List<ManageAction> = listOf(
        ManageAction(
            key = "folder_launcher_log",
            iconRes = R.drawable.feature_manage_ic_script,
            label = AppEnv.getString("folder_h2co3Launcher_log")
        ) { withTarget { p, v -> host.browseLauncherLog(p, v) } },
        ManageAction(
            key = "folder_game",
            iconRes = R.drawable.feature_manage_ic_game,
            label = AppEnv.getString("folder_game")
        ) { withTarget { p, v -> host.browse(p, v, "") } },
        ManageAction(
            key = "folder_mod",
            iconRes = R.drawable.feature_manage_ic_mod,
            label = AppEnv.getString("folder_mod")
        ) { withTarget { p, v -> host.browse(p, v, "mods") } },
        ManageAction(
            key = "folder_config",
            iconRes = R.drawable.feature_manage_ic_settings,
            label = AppEnv.getString("folder_config")
        ) { withTarget { p, v -> host.browse(p, v, "config") } },
        ManageAction(
            key = "folder_resourcepacks",
            iconRes = R.drawable.feature_manage_ic_texture,
            label = AppEnv.getString("folder_resourcepacks")
        ) { withTarget { p, v -> host.browse(p, v, "resourcepacks") } },
        ManageAction(
            key = "folder_shaderpacks",
            iconRes = R.drawable.feature_manage_ic_application,
            label = AppEnv.getString("folder_shaderpacks")
        ) { withTarget { p, v -> host.browse(p, v, "shaderpacks") } },
        ManageAction(
            key = "folder_screenshots",
            iconRes = R.drawable.feature_manage_ic_screenshot,
            label = AppEnv.getString("folder_screenshots")
        ) { withTarget { p, v -> host.browse(p, v, "screenshots") } },
        ManageAction(
            key = "folder_saves",
            iconRes = R.drawable.feature_manage_ic_earth,
            label = AppEnv.getString("folder_saves")
        ) { withTarget { p, v -> host.browse(p, v, "saves") } },
        ManageAction(
            key = "folder_log",
            iconRes = R.drawable.feature_manage_ic_script,
            label = AppEnv.getString("folder_log")
        ) { withTarget { p, v -> host.browse(p, v, "logs") } }
    )

    val rightActions: List<ManageAction> = listOf(
        ManageAction(
            key = "update",
            iconRes = R.drawable.feature_manage_ic_update,
            label = AppEnv.getString("version_update")
        ) { onUpdate() },
        ManageAction(
            key = "rename",
            iconRes = R.drawable.feature_manage_ic_edit,
            label = AppEnv.getString("version_manage_rename")
        ) { withTarget { p, v -> host.rename(p, v) } },
        ManageAction(
            key = "duplicate",
            iconRes = R.drawable.feature_manage_ic_duplicate,
            label = AppEnv.getString("version_manage_duplicate")
        ) { withTarget { p, v -> host.duplicate(p, v) } },
        ManageAction(
            key = "export",
            iconRes = R.drawable.feature_manage_ic_output,
            label = AppEnv.getString("modpack_export")
        ) { withTarget { p, v -> host.export(p, v) } },
        ManageAction(
            key = "redownload_assets",
            iconRes = R.drawable.feature_manage_ic_list,
            label = AppEnv.getString("version_manage_redownload_assets_index")
        ) { withTarget { p, v -> host.redownloadAssetIndex(p, v) } },
        ManageAction(
            key = "clear_libraries",
            iconRes = R.drawable.feature_manage_ic_delete,
            label = AppEnv.getString("version_manage_remove_libraries")
        ) { profile?.let { host.clearLibraries(it) } },
        ManageAction(
            key = "clean_junk",
            iconRes = R.drawable.feature_manage_ic_delete,
            label = AppEnv.getString("version_manage_clean")
        ) { withTarget { p, v -> host.clearJunkFiles(p, v) } }
    )

    fun loadVersion(profile: Profile?, version: String?) {
        this.profile = profile
        this.version = version
        canUpdate = profile != null && version != null && profile.repository.isModpack(version)
    }

    fun onUpdate() {
        if (!canUpdate) {
            shakeTrigger++
            return
        }
        withTarget { p, v -> host.updateGame(p, v) }
    }

    private fun withTarget(block: (Profile, String) -> Unit) {
        val profile = profile ?: return
        val version = version ?: return
        block(profile, version)
    }
}

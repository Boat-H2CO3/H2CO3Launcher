package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3.manage.ModpackFileSelectionController
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3core.mod.ModAdviser
import org.koishi.launcher.h2co3core.mod.ModpackExportInfo
import org.koishi.launcher.h2co3library.component.BaseActivity
import java.io.File

internal fun createModpackFileSelectionController(
    activity: BaseActivity,
    profile: Profile,
    version: String,
    type: String,
    adviser: ModAdviser,
    exportInfo: ModpackExportInfo,
    file: File
): ModpackFileSelectionController {
    return ModpackFileSelectionController(
        LegacyModpackFileSelectionHost(activity, profile, version),
        version,
        type,
        adviser,
        exportInfo,
        file
    )
}

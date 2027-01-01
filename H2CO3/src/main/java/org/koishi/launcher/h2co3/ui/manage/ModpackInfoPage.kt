package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3.manage.ModpackInfoController
import org.koishi.launcher.h2co3.manage.ModpackInfoOptions
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3core.mod.ModpackExportInfo
import org.koishi.launcher.h2co3library.component.BaseActivity

internal fun createModpackInfoController(
    activity: BaseActivity,
    profile: Profile,
    version: String,
    type: String,
    options: ModpackExportInfo.Options
): ModpackInfoController {
    return ModpackInfoController(
        LegacyModpackInfoHost(activity, profile, version, type),
        ModpackInfoOptions.from(options)
    )
}

package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3.manage.ModpackTypeSelectionController
import org.koishi.launcher.h2co3.manage.ModpackTypeSelectionHost
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3library.component.BaseActivity

object ModpackTypeSelectionPage {
    const val MODPACK_TYPE_MCBBS: String = ModpackTypeSelectionHost.TYPE_MCBBS
    const val MODPACK_TYPE_MULTIMC: String = ModpackTypeSelectionHost.TYPE_MULTIMC
    const val MODPACK_TYPE_SERVER: String = ModpackTypeSelectionHost.TYPE_SERVER

    internal fun createController(
        activity: BaseActivity,
        profile: Profile,
        version: String
    ): ModpackTypeSelectionController {
        return ModpackTypeSelectionController(
            LegacyModpackTypeSelectionHost(activity, profile, version)
        )
    }
}

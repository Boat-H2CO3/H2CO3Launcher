package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.ModUpdatesController
import org.koishi.launcher.h2co3core.mod.LocalModFile
import org.koishi.launcher.h2co3core.mod.ModManager

internal fun createModUpdatesController(
    context: Context,
    onRefresh: Runnable,
    modManager: ModManager,
    list: List<LocalModFile.ModUpdate>
): ModUpdatesController {
    return ModUpdatesController(LegacyModUpdatesHost(context, onRefresh, modManager), list)
}

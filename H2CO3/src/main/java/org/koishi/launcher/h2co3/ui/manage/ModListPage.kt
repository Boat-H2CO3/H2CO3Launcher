package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.ModListController
import org.koishi.launcher.h2co3library.component.BaseActivity

internal fun createModListController(context: Context): ModListController {
    return ModListController(context, LegacyModListHost(context as BaseActivity))
}

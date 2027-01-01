package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.WorldListController
import org.koishi.launcher.h2co3library.component.BaseActivity

internal fun createWorldListController(context: Context): WorldListController {
    return WorldListController(context, LegacyManageHost(context as BaseActivity))
}

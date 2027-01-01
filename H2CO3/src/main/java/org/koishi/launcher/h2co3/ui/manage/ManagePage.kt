package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.ManagePageController
import org.koishi.launcher.h2co3library.component.BaseActivity

internal fun createManagePageController(context: Context): ManagePageController {
    return ManagePageController(AppManagePageHost(context as BaseActivity))
}

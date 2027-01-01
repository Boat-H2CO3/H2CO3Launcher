package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.InstallerListController
import org.koishi.launcher.h2co3library.component.BaseActivity

internal fun createInstallerListController(context: Context): InstallerListController {
    return InstallerListController(context, LegacyInstallerListHost(context as BaseActivity))
}

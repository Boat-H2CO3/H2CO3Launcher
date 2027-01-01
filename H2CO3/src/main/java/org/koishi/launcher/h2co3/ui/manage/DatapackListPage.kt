package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.DatapackListController
import org.koishi.launcher.h2co3library.component.BaseActivity
import java.nio.file.Path

internal fun createDatapackListController(context: Context, worldDir: Path): DatapackListController {
    val controller = DatapackListController(LegacyDatapackListHost(context as BaseActivity), worldDir)
    controller.refresh()
    return controller
}

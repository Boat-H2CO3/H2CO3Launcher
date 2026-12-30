package org.koishi.launcher.h2co3.ui.setting

import android.app.Activity
import android.content.Context
import org.koishi.launcher.h2co3.settings.LauncherSettingsScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

/**
 * Legacy page-framework wrapper around the Compose launcher settings screen.
 */
class LauncherSettingPage(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout
) : H2CO3LauncherCommonPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        LauncherSettingsScreen(activity = context as Activity)
    }
) {
    override fun refresh(vararg param: Any?): Task<*>? = null
}

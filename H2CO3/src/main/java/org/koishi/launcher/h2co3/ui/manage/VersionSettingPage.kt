package org.koishi.launcher.h2co3.ui.manage

import android.app.Activity
import android.content.Context
import org.koishi.launcher.h2co3.control.SelectControllerDialog
import org.koishi.launcher.h2co3.ui.setting.JavaManageDialog
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.setting.VersionSettingsController
import org.koishi.launcher.h2co3.ui.setting.VersionSettingsHost

internal fun createVersionSettingsController(
    context: Context,
    id: Int,
    globalSetting: Boolean
): VersionSettingsController {
    val activity = context as Activity
    val host = object : VersionSettingsHost {
        override fun showJavaDialog(onSelected: (String) -> Unit) {
            val dialog = JavaManageDialog(
                activity,
                object : JavaManageDialog.OnSelectedListener {
                    override fun invoke(name: String?) {
                        if (name != null) {
                            onSelected(name)
                        }
                    }
                }
            )
            dialog.createDialog()
        }

        override fun showControllerDialog(
            currentController: String,
            onSelected: (String) -> Unit
        ) {
            SelectControllerDialog(
                activity,
                currentController,
                SelectControllerDialog.Callback { controller ->
                    if (controller != null) {
                        onSelected(controller.getId())
                    }
                }
            ).show()
        }

        override fun onRunDirectoryChange(profile: Profile, versionId: String?) {
            ManageNavigator.onRunDirectoryChange(profile, versionId)
        }
    }
    return VersionSettingsController(
        activity = activity,
        pageId = id,
        globalSetting = globalSetting,
        host = host,
        trackRunDirectoryChange = id == ManageNavigator.PAGE_ID_MANAGE_SETTING
    )
}

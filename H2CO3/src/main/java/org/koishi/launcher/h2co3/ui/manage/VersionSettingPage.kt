package org.koishi.launcher.h2co3.ui.manage

import android.app.Activity
import android.content.Context
import org.koishi.launcher.h2co3.control.SelectControllerDialog
import org.koishi.launcher.h2co3.ui.setting.JavaManageDialog
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.settings.VersionSettingsController
import org.koishi.launcher.h2co3.settings.VersionSettingsHost
import org.koishi.launcher.h2co3.settings.VersionSettingsScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

class VersionSettingPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val controller: VersionSettingsController
) : H2CO3LauncherCommonPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        VersionSettingsScreen(controller = controller)
    }
), ManageUI.VersionLoadable {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        globalSetting: Boolean
    ) : this(context, id, parent, createController(context, id, globalSetting))

    override fun loadVersion(profile: Profile?, version: String?) {
        if (profile != null) {
            controller.loadVersion(profile, version)
        }
    }

    override fun onResume() {
        super.onResume()
        controller.onResume()
    }

    override fun onDestroy() {
        super.onDestroy()
        controller.dispose()
    }

    override fun refresh(vararg param: Any?): Task<*>? = null

    companion object {
        private fun createController(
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
                    ManagePageManager.instance?.onRunDirectoryChange(profile, versionId)
                }
            }
            return VersionSettingsController(
                activity = activity,
                pageId = id,
                globalSetting = globalSetting,
                host = host,
                trackRunDirectoryChange = id == ManagePageManager.PAGE_ID_MANAGE_SETTING
            )
        }
    }
}

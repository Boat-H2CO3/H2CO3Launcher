package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.ManagePageController
import org.koishi.launcher.h2co3.manage.ManagePageScreen
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private class ManagePageDeps(
    val controller: ManagePageController
)

/**
 * Compose manage home page (directory shortcuts and instance actions).
 * Entry stays in ManagePageManager so navigation and version load stay the same.
 */
class ManagePage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: ManagePageDeps
) : H2CO3LauncherCommonPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        ManagePageScreen(controller = deps.controller)
    }
), ManageUI.VersionLoadable {

    constructor(context: Context, id: Int, parent: H2CO3LauncherUILayout) : this(
        context,
        id,
        parent,
        createDeps(context, parent)
    )

    override fun loadVersion(profile: Profile?, version: String?) {
        deps.controller.loadVersion(profile, version)
    }

    override fun refresh(vararg param: Any?): Task<*>? = null

    companion object {
        private fun createDeps(context: Context, parent: H2CO3LauncherUILayout): ManagePageDeps {
            val activity = context as BaseActivity
            val host = LegacyManagePageHost(activity, parent)
            return ManagePageDeps(ManagePageController(host))
        }
    }
}

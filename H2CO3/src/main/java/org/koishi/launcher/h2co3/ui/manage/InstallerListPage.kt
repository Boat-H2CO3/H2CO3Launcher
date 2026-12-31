package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.InstallerListController
import org.koishi.launcher.h2co3.manage.InstallerListScreen
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private class InstallerListDeps(
    val controller: InstallerListController
)

/**
 * Compose installer list page for the manage tab. Entry stays in the legacy
 * ManagePageManager so back stack and temp pages remain unchanged.
 */
class InstallerListPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: InstallerListDeps
) : H2CO3LauncherCommonPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        InstallerListScreen(controller = deps.controller)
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
        private fun createDeps(context: Context, parent: H2CO3LauncherUILayout): InstallerListDeps {
            val activity = context as BaseActivity
            val host = LegacyInstallerListHost(activity, parent)
            return InstallerListDeps(InstallerListController(context, host))
        }
    }
}

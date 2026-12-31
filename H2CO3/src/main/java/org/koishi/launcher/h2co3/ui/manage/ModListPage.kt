package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.ModListController
import org.koishi.launcher.h2co3.manage.ModListScreen
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private class ModListDeps(
    val controller: ModListController
)

/**
 * Compose local mod list page for the manage tab. Entry stays in the legacy
 * ManagePageManager so back stack and temp pages remain unchanged.
 */
class ModListPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: ModListDeps
) : H2CO3LauncherCommonPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        ModListScreen(controller = deps.controller)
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

    fun refresh() {
        deps.controller.refresh()
    }

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onDestroy() {
        deps.controller.dispose()
        super.onDestroy()
    }

    companion object {
        private fun createDeps(context: Context, parent: H2CO3LauncherUILayout): ModListDeps {
            val activity = context as BaseActivity
            val host = LegacyModListHost(activity, parent)
            return ModListDeps(ModListController(context, host))
        }
    }
}

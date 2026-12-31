package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.ModUpdatesController
import org.koishi.launcher.h2co3.manage.ModUpdatesScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.mod.LocalModFile
import org.koishi.launcher.h2co3core.mod.ModManager
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private class ModUpdatesDeps(
    val controller: ModUpdatesController
)

/**
 * Compose replacement for the legacy mod updates temp page. Still extends
 * [H2CO3LauncherTempPage] so ManagePageManager's temp page stack and
 * back/dismiss animations stay unchanged.
 */
class ModUpdatesPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: ModUpdatesDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        ModUpdatesScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        modListPage: ModListPage,
        modManager: ModManager,
        list: List<LocalModFile.ModUpdate>
    ) : this(
        context,
        id,
        parent,
        createDeps(context, modListPage, modManager, list)
    )

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }

    override fun onDestroy() {
        deps.controller.dispose()
        super.onDestroy()
    }

    companion object {
        private fun createDeps(
            context: Context,
            modListPage: ModListPage,
            modManager: ModManager,
            list: List<LocalModFile.ModUpdate>
        ): ModUpdatesDeps {
            val host = LegacyModUpdatesHost(context, modListPage, modManager)
            return ModUpdatesDeps(ModUpdatesController(host, list))
        }
    }
}

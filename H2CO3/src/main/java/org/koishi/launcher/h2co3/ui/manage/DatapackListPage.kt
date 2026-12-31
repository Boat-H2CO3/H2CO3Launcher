package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.DatapackListController
import org.koishi.launcher.h2co3.manage.DatapackListScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.nio.file.Path

private class DatapackListDeps(
    val controller: DatapackListController
)

/**
 * Compose replacement for the legacy datapack list temp page. Still extends
 * [H2CO3LauncherTempPage] so ManagePageManager's temp page stack and
 * back/dismiss animations stay unchanged.
 */
class DatapackListPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: DatapackListDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        DatapackListScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        worldDir: Path
    ) : this(
        context,
        id,
        parent,
        createDeps(context, worldDir)
    )

    override fun onStart() {
        super.onStart()
        deps.controller.refresh()
    }

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }

    override fun onDestroy() {
        deps.controller.dispose()
        super.onDestroy()
    }

    companion object {
        private fun createDeps(context: Context, worldDir: Path): DatapackListDeps {
            val activity = context as BaseActivity
            val host = LegacyDatapackListHost(activity)
            return DatapackListDeps(DatapackListController(host, worldDir))
        }
    }
}

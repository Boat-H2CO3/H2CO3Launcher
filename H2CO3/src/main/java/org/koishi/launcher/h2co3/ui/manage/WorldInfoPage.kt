package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.WorldInfoController
import org.koishi.launcher.h2co3.manage.WorldInfoScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.game.World
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.IOException

private class WorldInfoDeps(
    val controller: WorldInfoController
)

/**
 * Compose replacement for the legacy world info temp page. The NBT
 * read/edit/write logic is preserved in [WorldInfoController].
 */
class WorldInfoPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: WorldInfoDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        WorldInfoScreen(controller = deps.controller)
    }
) {

    @Throws(IOException::class)
    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        world: World
    ) : this(
        context,
        id,
        parent,
        createDeps(context, world)
    )

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }

    companion object {
        @Throws(IOException::class)
        private fun createDeps(context: Context, world: World): WorldInfoDeps {
            return WorldInfoDeps(WorldInfoController(context, world))
        }
    }
}

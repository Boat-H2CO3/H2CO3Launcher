package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.WorldInfoController
import org.koishi.launcher.h2co3core.game.World
import java.io.IOException

@Throws(IOException::class)
internal fun createWorldInfoController(context: Context, world: World): WorldInfoController {
    return WorldInfoController(context, world)
}

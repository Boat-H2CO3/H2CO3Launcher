package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3core.game.World
import java.nio.file.Path

/**
 * Host bridge from the Compose manage pages to legacy app functionality
 * (file picker, world import/name dialog, world info, datapacks, export).
 */
interface ManageHost {
    fun addWorld(savesDir: Path, onInstalled: () -> Unit)
    fun showWorldInfo(world: World)
    fun manageDatapacks(world: World)
    fun exportWorld(world: World)
}

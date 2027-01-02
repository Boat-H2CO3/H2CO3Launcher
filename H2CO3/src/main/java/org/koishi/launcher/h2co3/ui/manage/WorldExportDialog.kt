package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import android.content.Context
import org.koishi.launcher.h2co3.manage.WorldExportController
import org.koishi.launcher.h2co3.manage.WorldExportScreen
import org.koishi.launcher.h2co3core.game.World

/**
 * Compose replacement for the legacy world export dialog.
 */
class WorldExportDialog(
    context: Context,
    world: World,
    parent: String
) : H2CO3ComposeDialog(context) {

    init {
        setCancelable(false)
        val host = AppWorldExportHost(context, world, parent)
        val controller = WorldExportController(world.worldName, parent, host)
        setDialogContent {
                WorldExportScreen(
                    controller = controller,
                    onExport = {
                        if (controller.submit()) {
                            dismiss()
                        }
                    },
                    onCancel = { dismiss() }
                )
        }
    }
}

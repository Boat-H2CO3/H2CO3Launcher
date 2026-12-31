package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.WorldExportController
import org.koishi.launcher.h2co3.manage.WorldExportScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.game.World
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Compose replacement for the legacy world export dialog.
 */
class WorldExportDialog(
    context: Context,
    world: World,
    parent: String
) : H2CO3LauncherDialog(context) {

    init {
        setCancelable(false)
        val host = LegacyWorldExportHost(context, world, parent)
        val controller = WorldExportController(world.worldName, parent, host)
        setContentView(
            ComposePage.createDialogView(this) {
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
        )
    }
}

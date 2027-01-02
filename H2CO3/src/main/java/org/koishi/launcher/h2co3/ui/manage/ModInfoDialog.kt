package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import android.content.Context
import org.koishi.launcher.h2co3.manage.ModInfoController
import org.koishi.launcher.h2co3.manage.ModInfoHost
import org.koishi.launcher.h2co3.manage.ModInfoScreen
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3core.mod.LocalModFile

/**
 * Compose replacement for the legacy local mod info dialog.
 */
class ModInfoDialog(
    context: Context,
    localModFile: LocalModFile
) : H2CO3ComposeDialog(context) {

    init {
        setCancelable(false)
        val host = object : ModInfoHost {
            override fun openLink(url: String) {
                AndroidUtils.openLink(context, url)
            }
        }
        val controller = ModInfoController(localModFile, host)
        setDialogContent {
                ModInfoScreen(controller = controller, onDismiss = { dismiss() })
        }
    }
}

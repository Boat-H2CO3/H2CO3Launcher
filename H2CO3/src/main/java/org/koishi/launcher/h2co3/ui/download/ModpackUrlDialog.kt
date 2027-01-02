package org.koishi.launcher.h2co3.ui.download

import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import android.content.Context
import org.koishi.launcher.h2co3.download.ModpackUrlController
import org.koishi.launcher.h2co3.download.ModpackUrlScreen

/**
 * Compose replacement for the legacy remote modpack URL dialog.
 */
class ModpackUrlDialog(
    context: Context,
    private val callback: Callback
) : H2CO3ComposeDialog(context) {

    init {
        setCancelable(false)
        val controller = ModpackUrlController(
            onPositive = { callback.onPositive(it) },
            onSuccess = { dismiss() }
        )
        setDialogContent {
                ModpackUrlScreen(controller = controller, onCancel = { dismiss() })
        }
    }

    fun interface Callback {
        fun onPositive(urlString: String)
    }
}

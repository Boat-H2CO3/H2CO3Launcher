package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import org.koishi.launcher.h2co3.download.ModpackUrlController
import org.koishi.launcher.h2co3.download.ModpackUrlScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Compose replacement for the legacy remote modpack URL dialog.
 */
class ModpackUrlDialog(
    context: Context,
    private val callback: Callback
) : H2CO3LauncherDialog(context) {

    init {
        setCancelable(false)
        val controller = ModpackUrlController(
            onPositive = { callback.onPositive(it) },
            onSuccess = { dismiss() }
        )
        setContentView(
            ComposePage.createDialogView(this) {
                ModpackUrlScreen(controller = controller, onCancel = { dismiss() })
            }
        )
    }

    fun interface Callback {
        fun onPositive(urlString: String)
    }
}

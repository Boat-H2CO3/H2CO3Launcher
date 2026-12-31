package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import org.koishi.launcher.h2co3.download.DownloadAddonController
import org.koishi.launcher.h2co3.download.DownloadAddonScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Compose replacement for the legacy add-on download filename dialog.
 */
class DownloadAddonDialog(
    context: Context,
    name: String,
    private val callback: Callback
) : H2CO3LauncherDialog(context) {

    init {
        setCancelable(false)
        val controller = DownloadAddonController(
            initialName = name,
            onPositive = { callback.onPositive(it) },
            onSuccess = { dismiss() }
        )
        setContentView(
            ComposePage.createDialogView(this) {
                DownloadAddonScreen(controller = controller, onCancel = { dismiss() })
            }
        )
    }

    fun interface Callback {
        fun onPositive(name: String)
    }
}

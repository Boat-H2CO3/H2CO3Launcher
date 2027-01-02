package org.koishi.launcher.h2co3.ui.download

import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import android.content.Context
import org.koishi.launcher.h2co3.download.DownloadAddonController
import org.koishi.launcher.h2co3.download.DownloadAddonScreen

/**
 * Compose replacement for the legacy add-on download filename dialog.
 */
class DownloadAddonDialog(
    context: Context,
    name: String,
    private val callback: Callback
) : H2CO3ComposeDialog(context) {

    init {
        setCancelable(false)
        val controller = DownloadAddonController(
            initialName = name,
            onPositive = { callback.onPositive(it) },
            onSuccess = { dismiss() }
        )
        setDialogContent {
                DownloadAddonScreen(controller = controller, onCancel = { dismiss() })
        }
    }

    fun interface Callback {
        fun onPositive(name: String)
    }
}

package org.koishi.launcher.h2co3.ui.version

import android.content.Context
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.version.RenameVersionController
import org.koishi.launcher.h2co3.version.RenameVersionScreen
import org.koishi.launcher.h2co3core.util.FutureCallback
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog
import java.util.concurrent.CompletableFuture
import java.util.function.Consumer

/**
 * Compose replacement for the legacy version rename dialog.
 */
class RenameVersionDialog(
    context: Context,
    oldName: String,
    callback: FutureCallback<String>
) : H2CO3LauncherDialog(context) {

    private val future = CompletableFuture<String>()

    init {
        setCancelable(false)
        val controller = RenameVersionController(
            initialName = oldName,
            onRename = { value, resolve, reject ->
                callback.call(value, Runnable { resolve() }, Consumer { reject(it) })
            },
            onSuccess = { name ->
                future.complete(name)
                dismiss()
            }
        )
        setContentView(
            ComposePage.createDialogView(this) {
                RenameVersionScreen(controller = controller, onCancel = { dismiss() })
            }
        )
    }

    fun getFuture(): CompletableFuture<String> = future
}

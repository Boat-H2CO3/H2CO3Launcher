package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.WorldNameController
import org.koishi.launcher.h2co3.manage.WorldNameScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.util.FutureCallback
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog
import java.util.function.Consumer

/**
 * Compose replacement for the legacy world import rename dialog.
 */
class WorldNameDialog(
    context: Context,
    name: String,
    callback: FutureCallback<String>
) : H2CO3LauncherDialog(context) {

    init {
        setCancelable(false)
        val controller = WorldNameController(
            initialName = name,
            submitHandler = { value, resolve, reject ->
                callback.call(value, Runnable { resolve() }, Consumer { reject(it) })
            },
            onSuccess = { dismiss() }
        )
        setContentView(
            ComposePage.createDialogView(this) {
                WorldNameScreen(controller = controller, onCancel = { dismiss() })
            }
        )
    }
}

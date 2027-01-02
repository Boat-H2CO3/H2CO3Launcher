package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import android.content.Context
import org.koishi.launcher.h2co3.manage.WorldNameController
import org.koishi.launcher.h2co3.manage.WorldNameScreen
import org.koishi.launcher.h2co3core.util.FutureCallback
import java.util.function.Consumer

/**
 * Compose replacement for the legacy world import rename dialog.
 */
class WorldNameDialog(
    context: Context,
    name: String,
    callback: FutureCallback<String>
) : H2CO3ComposeDialog(context) {

    init {
        setCancelable(false)
        val controller = WorldNameController(
            initialName = name,
            submitHandler = { value, resolve, reject ->
                callback.call(value, Runnable { resolve() }, Consumer { reject(it) })
            },
            onSuccess = { dismiss() }
        )
        setDialogContent {
                WorldNameScreen(controller = controller, onCancel = { dismiss() })
        }
    }
}

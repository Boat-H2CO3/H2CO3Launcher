package org.koishi.launcher.h2co3.ui.controller

import android.content.Context
import org.koishi.launcher.h2co3.controller.ControllerInfoDialogController
import org.koishi.launcher.h2co3.controller.ControllerInfoDialogScreen
import org.koishi.launcher.h2co3.setting.Controller
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Compose replacement for the legacy controller metadata dialog.
 */
class ControllerInfoDialog(
    context: Context,
    create: Boolean,
    controller: Controller,
    private val callback: Callback
) : H2CO3LauncherDialog(context) {

    private lateinit var state: ControllerInfoDialogController

    init {
        setCancelable(false)
        state = ControllerInfoDialogController(
            create = create,
            initial = controller,
            onPositive = { callback.onInfoGenerate(it) },
            onDismiss = { dismiss() }
        )
        setContentView(
            ComposePage.createDialogView(this) {
                ControllerInfoDialogScreen(controller = state)
            }
        )
    }

    fun interface Callback {
        fun onInfoGenerate(controller: Controller)
    }
}

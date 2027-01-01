package org.koishi.launcher.h2co3.ui.main

import android.content.Context
import org.koishi.launcher.h2co3.game.JarExecutorHelper
import org.koishi.launcher.h2co3.main.JarExecuteArgsScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Compose dialog for executing a Jar with custom arguments.
 */
class JarExecuteDialog(
    private val context: Context
) : H2CO3LauncherDialog(context) {

    init {
        setContentView(
            ComposePage.createDialogView(this) {
                JarExecuteArgsScreen(
                    onConfirm = { args ->
                        dismiss()
                        JarExecutorHelper.exec(
                            context,
                            null,
                            JarExecutorHelper.getJava(null),
                            args
                        )
                    },
                    onCancel = { dismiss() }
                )
            }
        )
    }
}

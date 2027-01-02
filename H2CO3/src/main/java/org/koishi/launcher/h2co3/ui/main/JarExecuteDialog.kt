package org.koishi.launcher.h2co3.ui.main

import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import android.content.Context
import org.koishi.launcher.h2co3.game.JarExecutorHelper
import org.koishi.launcher.h2co3.main.JarExecuteArgsScreen

/**
 * Compose dialog for executing a Jar with custom arguments.
 */
class JarExecuteDialog(
    context: Context
) : H2CO3ComposeDialog(context) {

    init {
        setDialogContent {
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
    }
}

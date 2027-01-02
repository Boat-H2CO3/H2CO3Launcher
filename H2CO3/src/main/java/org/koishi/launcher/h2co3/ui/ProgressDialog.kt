package org.koishi.launcher.h2co3.ui

import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog


import android.content.Context
import org.koishi.launcher.h2co3.compose.H2CO3LoadingIndicator

/**
 * Compose replacement for the blocking generic progress dialog.
 *
 * The caller owns the blocking task and dismisses this dialog when the task
 * completes; the spinner itself has no state or callbacks.
 */
class ProgressDialog(context: Context) : H2CO3ComposeDialog(context) {
    init {
        setCancelable(false)
        setCanceledOnTouchOutside(false)
        setDialogContent {
                H2CO3LoadingIndicator()
        }
        show()
    }
}

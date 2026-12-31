package org.koishi.launcher.h2co3.ui

import android.content.Context
import org.koishi.launcher.h2co3.compose.H2LoadingIndicator
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Compose replacement for the blocking generic progress dialog.
 *
 * The caller owns the blocking task and dismisses this dialog when the task
 * completes; the spinner itself has no state or callbacks.
 */
class ProgressDialog(context: Context) : H2CO3LauncherDialog(context) {
    init {
        setCancelable(false)
        setCanceledOnTouchOutside(false)
        setContentView(
            ComposePage.createDialogView(this) {
                H2LoadingIndicator()
            }
        )
        show()
    }
}

package org.koishi.launcher.h2co3.ui.account

import android.content.Context
import org.koishi.launcher.h2co3.account.TipReLoginController
import org.koishi.launcher.h2co3.account.TipReLoginDialogScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.auth.Account
import org.koishi.launcher.h2co3core.auth.AuthInfo
import org.koishi.launcher.h2co3core.auth.AuthenticationException
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog
import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture

/**
 * Compose replacement for the legacy "credentials expired" dialog shown when a
 * launch-time login requires re-authentication.
 */
class TipReLoginDialog(
    context: Context,
    private val account: Account,
    private val future: CompletableFuture<Task<AuthInfo>>
) : H2CO3LauncherDialog(context) {

    private lateinit var controller: TipReLoginController

    init {
        setCancelable(false)
        controller = TipReLoginController(
            onSkip = { completeSkip() },
            onOk = {
                future.completeExceptionally(CancellationException())
                dismiss()
            }
        )
        setContentView(
            ComposePage.createDialogView(this) {
                TipReLoginDialogScreen(controller = controller)
            }
        )
    }

    private fun completeSkip() {
        try {
            future.complete(Task.completed(account.playOffline()))
        } catch (e: AuthenticationException) {
            future.completeExceptionally(e)
        }
        dismiss()
    }
}

package org.koishi.launcher.h2co3.ui.account

import android.content.Context
import org.koishi.launcher.h2co3.account.SkipLoginController
import org.koishi.launcher.h2co3.account.SkipLoginDialogScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.auth.Account
import org.koishi.launcher.h2co3core.auth.AuthInfo
import org.koishi.launcher.h2co3core.auth.AuthenticationException
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog
import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture
import java.util.function.Supplier

/**
 * Compose replacement for the legacy skip-login dialog shown when account
 * authentication fails during launch.
 */
class SkipLoginDialog(
    context: Context,
    private val account: Account,
    private val future: CompletableFuture<Task<AuthInfo>>,
    private val retryAction: Supplier<Task<AuthInfo>>
) : H2CO3LauncherDialog(context) {

    private lateinit var controller: SkipLoginController

    init {
        setCancelable(false)
        controller = SkipLoginController(
            onRetry = {
                future.complete(retryAction.get())
                dismiss()
            },
            onSkip = { completeSkip() },
            onCancel = {
                future.completeExceptionally(CancellationException())
                dismiss()
            }
        )
        setContentView(
            ComposePage.createDialogView(this) {
                SkipLoginDialogScreen(controller = controller)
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

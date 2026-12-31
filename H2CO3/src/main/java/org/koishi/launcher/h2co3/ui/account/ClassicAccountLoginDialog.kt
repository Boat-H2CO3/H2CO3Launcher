package org.koishi.launcher.h2co3.ui.account

import android.content.Context
import org.koishi.launcher.h2co3.account.ClassicLoginController
import org.koishi.launcher.h2co3.account.ClassicLoginDialogScreen
import org.koishi.launcher.h2co3.account.ClassicLoginHost
import org.koishi.launcher.h2co3.setting.Accounts
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.auth.AuthInfo
import org.koishi.launcher.h2co3core.auth.ClassicAccount
import org.koishi.launcher.h2co3library.R as UiKitR
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog
import java.util.function.Consumer

/**
 * Compose replacement for the legacy classic-account re-login dialog. The
 * legacy dialog shell had no content; this implementation asks for the
 * account password and completes the login on a background task.
 */
class ClassicAccountLoginDialog(
    context: Context,
    account: ClassicAccount,
    private val success: Consumer<AuthInfo>,
    private val failed: Runnable
) : H2CO3LauncherDialog(context), ClassicLoginHost {

    private lateinit var controller: ClassicLoginController

    init {
        setCancelable(false)
        controller = ClassicLoginController(
            account = account,
            host = this,
            onSuccess = {
                success.accept(it)
                dismiss()
            },
            onFailed = { failed.run() }
        )
        setContentView(
            ComposePage.createDialogView(this) {
                ClassicLoginDialogScreen(
                    controller = controller,
                    onCancel = { dismiss() }
                )
            }
        )
    }

    override fun dismiss() {
        if (::controller.isInitialized) {
            controller.dispose()
        }
        super.dismiss()
    }

    override fun showError(exception: Exception) {
        val builder = H2CO3LauncherAlertDialog.Builder(context)
        builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT)
        builder.setMessage(Accounts.localizeErrorMessage(context, exception))
        builder.setCancelable(false)
        builder.setNegativeButton(context.getString(UiKitR.string.dialog_positive), null)
        builder.create().show()
    }
}

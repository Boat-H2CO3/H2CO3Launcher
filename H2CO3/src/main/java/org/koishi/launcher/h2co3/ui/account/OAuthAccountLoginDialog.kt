package org.koishi.launcher.h2co3.ui.account

import org.koishi.launcher.h2co3.compose.dialog.H2ComposeDialog
import android.content.Context
import org.koishi.launcher.h2co3.account.OAuthLoginController
import org.koishi.launcher.h2co3.account.OAuthLoginDialogScreen
import org.koishi.launcher.h2co3.account.OAuthLoginHost
import org.koishi.launcher.h2co3.setting.Accounts
import org.koishi.launcher.h2co3.ui.ComposeAlertDialog
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3core.auth.AuthInfo
import org.koishi.launcher.h2co3core.auth.OAuthAccount
import org.koishi.launcher.h2co3library.R as UiKitR
import java.util.function.Consumer

/**
 * Compose replacement for the legacy OAuth re-login dialog.
 */
class OAuthAccountLoginDialog(
    context: Context,
    account: OAuthAccount,
    private val success: Consumer<AuthInfo>,
    private val failed: Runnable
) : H2ComposeDialog(context), OAuthLoginHost {

    private lateinit var controller: OAuthLoginController

    init {
        setCancelable(false)
        controller = OAuthLoginController(
            account = account,
            host = this,
            onSuccess = {
                success.accept(it)
                dismiss()
            },
            onFailed = { failed.run() }
        )
        setDialogContent {
                OAuthLoginDialogScreen(
                    controller = controller,
                    onCancel = { dismiss() }
                )
        }
    }

    override fun dismiss() {
        if (::controller.isInitialized) {
            controller.dispose()
        }
        super.dismiss()
    }

    override fun copyText(text: String) {
        AndroidUtils.copyText(context, text)
    }

    override fun showError(exception: Exception) {
        ComposeAlertDialog.show(
            context = context,
            message = Accounts.localizeErrorMessage(context, exception),
            positiveText = context.getString(UiKitR.string.dialog_positive),
            cancelable = false
        )
    }
}

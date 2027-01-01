package org.koishi.launcher.h2co3.ui.account

import android.content.Context
import org.koishi.launcher.h2co3.account.CreateAccountController
import org.koishi.launcher.h2co3.account.CreateAccountDialogScreen
import org.koishi.launcher.h2co3.account.CreateAccountHost
import org.koishi.launcher.h2co3.setting.Accounts
import org.koishi.launcher.h2co3.ui.ComposeAlertDialog
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.navigation.LauncherNavigator
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.auth.Account
import org.koishi.launcher.h2co3core.auth.AccountFactory
import org.koishi.launcher.h2co3core.auth.CharacterSelector
import org.koishi.launcher.h2co3core.auth.authlibinjector.AuthlibInjectorServer
import org.koishi.launcher.h2co3library.R as UiKitR
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Compose replacement for the legacy account creation dialog.
 *
 * Tabs/details/login state live in :ui; character selection,
 * warning/error dialogs and link/clipboard actions stay behind the host bridge.
 */
class CreateAccountDialog(
    context: Context,
    factory: AccountFactory<*>?
) : H2CO3LauncherDialog(context), CreateAccountHost {

    constructor(context: Context, server: AuthlibInjectorServer) : this(
        context,
        Accounts.getAccountFactoryByAuthlibInjectorServer(server)
    )

    private lateinit var controller: CreateAccountController

    init {
        setCancelable(false)
        controller = CreateAccountController(
            factory = factory,
            host = this,
            onDismiss = { dismiss() }
        )
        setContentView(
            ComposePage.createDialogView(this) {
                CreateAccountDialogScreen(controller = controller)
            }
        )
    }

    fun createDialog() {
        show()
    }

    override fun dismiss() {
        if (::controller.isInitialized) {
            controller.dispose()
        }
        super.dismiss()
    }

    override fun createCharacterSelector(): CharacterSelector {
        return CharacterSelectorDialog(context)
    }

    override fun copyText(text: String) {
        AndroidUtils.copyText(context, text)
    }

    override fun openLink(url: String) {
        AndroidUtils.openLink(context, url)
    }

    override fun showWarning(
        title: String,
        message: String,
        onConfirm: () -> Unit,
        onCancel: () -> Unit
    ) {
        ComposeAlertDialog.show(
            context = context,
            title = title,
            message = message,
            positiveText = context.getString(UiKitR.string.dialog_positive),
            negativeText = context.getString(UiKitR.string.dialog_negative),
            cancelable = false,
            onPositive = onConfirm,
            onNegative = onCancel
        )
    }

    override fun showError(exception: Exception) {
        ComposeAlertDialog.show(
            context = context,
            title = AppEnv.getString("message_error"),
            message = Accounts.localizeErrorMessage(context, exception),
            positiveText = context.getString(UiKitR.string.dialog_positive),
            cancelable = false
        )
    }

    override fun onAccountCreated(account: Account) {
        LauncherNavigator.Default.homeActions?.refreshHome()
    }
}

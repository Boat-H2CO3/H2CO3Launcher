package org.koishi.launcher.h2co3.ui.account

import android.view.WindowManager
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.account.AccountDialogController
import org.koishi.launcher.h2co3.account.AccountDialogHost
import org.koishi.launcher.h2co3.account.AccountDialogScreen
import org.koishi.launcher.h2co3.setting.Accounts
import org.koishi.launcher.h2co3.setting.ConfigHolder.config
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.main.MainUI
import org.koishi.launcher.h2co3core.auth.Account
import org.koishi.launcher.h2co3core.auth.authlibinjector.AuthlibInjectorServer
import org.koishi.launcher.h2co3core.auth.microsoft.MicrosoftAccount
import org.koishi.launcher.h2co3core.auth.offline.OfflineAccount
import org.koishi.launcher.h2co3core.auth.yggdrasil.YggdrasilAccount
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Compose replacement for the legacy main account dialog.
 *
 * Account list rows, authlib-injector server rows and the add-account actions
 * live in :feature-account; legacy create/login/skin dialogs and task handling
 * stay behind [AccountDialogHost].
 */
class AccountDialog(
    private val activity: BaseActivity
) : H2CO3LauncherDialog(activity), AccountDialogHost {

    private lateinit var controller: AccountDialogController

    init {
        setCancelable(true)
        controller = AccountDialogController(this)
        setContentView(
            ComposePage.createDialogView(this) {
                AccountDialogScreen(controller = controller)
            }
        )
        window?.setLayout(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.MATCH_PARENT
        )
    }

    override fun dismiss() {
        if (::controller.isInitialized) {
            controller.dispose()
        }
        super.dismiss()
    }

    override fun addOfflineAccount() {
        CreateAccountDialog(activity, Accounts.FACTORY_OFFLINE).createDialog()
    }

    override fun addMicrosoftAccount() {
        CreateAccountDialog(activity, Accounts.FACTORY_MICROSOFT).createDialog()
    }

    override fun addAuthServer() {
        AddAuthlibInjectorServerDialog(activity).dialog.show()
    }

    override fun addServerAccount(server: AuthlibInjectorServer) {
        CreateAccountDialog(activity, server).createDialog()
    }

    override fun removeServer(server: AuthlibInjectorServer) {
        config().getAuthlibInjectorServers().remove(server)
    }

    override fun refreshAccount(account: Account, onDone: () -> Unit) {
        val item = AccountListItem(activity, account)
        item.refreshAsync().whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallback { exception ->
                if (exception != null) {
                    val builder = H2CO3LauncherAlertDialog.Builder(activity)
                    builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT)
                    builder.setMessage(Accounts.localizeErrorMessage(activity, exception))
                    builder.setNegativeButton(
                        activity.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive),
                        null
                    )
                    builder.create().show()
                }
                item.refreshSkinBinding()
                onDone()
                onAccountsChanged()
            }
        ).start()
    }

    override fun uploadSkin(account: Account, onDone: () -> Unit) {
        val item = AccountListItem(activity, account)
        if (account is OfflineAccount || account is MicrosoftAccount || account !is YggdrasilAccount) {
            try {
                item.uploadSkin()
            } catch (e: Exception) {
                // No upload task was created.
            }
            onDone()
            return
        }
        Thread {
            try {
                val uploadTask = item.uploadSkin()?.get()
                Schedulers.androidUIThread().execute {
                    if (uploadTask == null) {
                        onDone()
                    } else {
                        val task = uploadTask
                        task.whenComplete(
                            Schedulers.androidUIThread(),
                            Task.FinalizedCallback {
                                item.refreshSkinBinding()
                                onDone()
                            }
                        ).start()
                    }
                }
            } catch (e: Exception) {
                Schedulers.androidUIThread().execute { onDone() }
            }
        }.start()
    }

    override fun onAccountsChanged() {
        MainUI.getInstance()?.refresh()?.start()
    }
}

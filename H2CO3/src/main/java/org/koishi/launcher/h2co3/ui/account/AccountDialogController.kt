package org.koishi.launcher.h2co3.ui.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3core.auth.Account
import org.koishi.launcher.h2co3core.auth.authlibinjector.AuthlibInjectorServer
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3.setting.Accounts
import org.koishi.launcher.h2co3.setting.ConfigHolder.config
import org.koishi.launcher.h2co3core.task.Schedulers

/**
 * Host bridge from the Compose account dialog to legacy dialogs, skin upload
 * and main-screen refresh logic that is still app-side.
 */
interface AccountDialogHost {
    fun addOfflineAccount()
    fun addMicrosoftAccount()
    fun addAuthServer()
    fun addServerAccount(server: AuthlibInjectorServer)
    fun removeServer(server: AuthlibInjectorServer)
    fun refreshAccount(account: Account, onDone: () -> Unit)
    fun uploadSkin(account: Account, onDone: () -> Unit)
    fun onAccountsChanged()
}

/**
 * State and actions for the account dialog: account list (selection, portable
 * storage order, refresh, skin upload, delete) and authlib-injector servers.
 */
class AccountDialogController(
    private val host: AccountDialogHost
) {
    var accounts by mutableStateOf<List<Account>>(emptyList())
        private set
    var servers by mutableStateOf<List<AuthlibInjectorServer>>(emptyList())
        private set
    var selectedAccount by mutableStateOf<Account?>(null)
        private set

    private val refreshingIds = mutableStateMapOf<String, Boolean>()
    private val uploadingIds = mutableStateMapOf<String, Boolean>()

    private var disposed = false

    private val listener = InvalidationListener { scheduleSync() }

    init {
        Accounts.getAccounts().addListener(listener)
        config().getAuthlibInjectorServers().addListener(listener)
        Accounts.selectedAccountProperty().addListener(listener)
        sync()
    }

    private fun scheduleSync() {
        if (disposed) return
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            sync()
        } else {
            Schedulers.androidUIThread().execute { sync() }
        }
    }

    private fun sync() {
        if (disposed) return
        accounts = Accounts.getAccounts().toList()
        servers = config().getAuthlibInjectorServers().toList()
        selectedAccount = Accounts.getSelectedAccount()
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        Accounts.getAccounts().removeListener(listener)
        config().getAuthlibInjectorServers().removeListener(listener)
        Accounts.selectedAccountProperty().removeListener(listener)
    }

    fun isRefreshing(account: Account): Boolean = refreshingIds[account.identifier] == true

    fun isUploadingSkin(account: Account): Boolean = uploadingIds[account.identifier] == true

    fun addOfflineAccount() = host.addOfflineAccount()

    fun addMicrosoftAccount() = host.addMicrosoftAccount()

    fun addAuthServer() = host.addAuthServer()

    fun addServerAccount(server: AuthlibInjectorServer) = host.addServerAccount(server)

    fun removeServer(server: AuthlibInjectorServer) = host.removeServer(server)

    fun select(account: Account) {
        Accounts.setSelectedAccount(account)
        host.onAccountsChanged()
    }

    fun togglePortable(account: Account) {
        Accounts.getAccounts().remove(account)
        if (account.isPortable) {
            account.isPortable = false
            if (!Accounts.getAccounts().contains(account)) {
                Accounts.getAccounts().add(account)
            }
        } else {
            account.isPortable = true
            if (!Accounts.getAccounts().contains(account)) {
                var index = 0
                for (i in Accounts.getAccounts().size - 1 downTo 0) {
                    if (Accounts.getAccounts()[i].isPortable) {
                        index = i + 1
                        break
                    }
                }
                Accounts.getAccounts().add(index, account)
            }
        }
        host.onAccountsChanged()
    }

    fun remove(account: Account) {
        Accounts.getAccounts().remove(account)
        host.onAccountsChanged()
    }

    fun refresh(account: Account) {
        val id = account.identifier
        if (refreshingIds[id] == true) return
        refreshingIds[id] = true
        host.refreshAccount(account) {
            refreshingIds.remove(id)
        }
    }

    fun uploadSkin(account: Account) {
        val id = account.identifier
        if (uploadingIds[id] == true) return
        uploadingIds[id] = true
        host.uploadSkin(account) {
            uploadingIds.remove(id)
        }
    }
}

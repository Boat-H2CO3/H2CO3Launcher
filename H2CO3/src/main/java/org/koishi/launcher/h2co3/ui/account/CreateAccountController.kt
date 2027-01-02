package org.koishi.launcher.h2co3.ui.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.setting.Accounts
import org.koishi.launcher.h2co3.setting.ConfigHolder.config
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.auth.Account
import org.koishi.launcher.h2co3core.auth.AccountFactory
import org.koishi.launcher.h2co3core.auth.CharacterSelector
import org.koishi.launcher.h2co3core.auth.NoSelectedCharacterException
import org.koishi.launcher.h2co3core.auth.authlibinjector.AuthlibInjectorAccountFactory
import org.koishi.launcher.h2co3core.auth.authlibinjector.AuthlibInjectorServer
import org.koishi.launcher.h2co3core.auth.authlibinjector.BoundAuthlibInjectorAccountFactory
import org.koishi.launcher.h2co3core.auth.microsoft.MicrosoftAccountFactory
import org.koishi.launcher.h2co3core.auth.offline.OfflineAccountFactory
import org.koishi.launcher.h2co3.game.OAuthServer
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.task.TaskExecutor
import java.util.concurrent.Callable
import java.util.function.Consumer
import java.util.regex.Pattern

enum class AccountMethod {
    OFFLINE,
    MICROSOFT,
    EXTERNAL
}

interface CreateAccountHost {
    fun createCharacterSelector(): CharacterSelector
    fun copyText(text: String)
    fun openLink(url: String)
    fun showWarning(title: String, message: String, onConfirm: () -> Unit, onCancel: () -> Unit)
    fun showError(exception: Exception)
    fun onAccountCreated(account: Account)
}

/**
 * State and actions for the account creation dialog: method tabs, offline /
 * Microsoft / external credentials, login task and OAuth device code copy.
 */
class CreateAccountController(
    factory: AccountFactory<*>?,
    private val host: CreateAccountHost,
    private val onDismiss: () -> Unit
) {
    val showMethodSwitcher: Boolean = factory == null

    private var currentFactory: AccountFactory<*> =
        factory ?: run {
            val preferred = config().getPreferredLoginType()
            try {
                Accounts.getAccountFactory(preferred)
            } catch (e: IllegalArgumentException) {
                Accounts.FACTORY_OFFLINE
            }
        }

    var selectedTab by mutableIntStateOf(tabIndex(methodOf(currentFactory)))
        private set
    var username by mutableStateOf("")
        private set
    var password by mutableStateOf("")
        private set
    var loading by mutableStateOf(false)
        private set

    private var externalServer: AuthlibInjectorServer? = initialServer(currentFactory)
    private var loginTask: TaskExecutor? = null
    private var disposed = false

    private val deviceCodeListener = Consumer<OAuthServer.GrantDeviceCodeEvent> { event ->
        if (!disposed && event != null) {
            Schedulers.androidUIThread().execute {
                if (!disposed) {
                    host.copyText(event.userCode)
                }
            }
        }
    }

    init {
        Accounts.OAUTH_CALLBACK.onGrantDeviceCode.register(deviceCodeListener)
    }

    val method: AccountMethod
        get() = methodOf(currentFactory)

    val title: String
        get() = if (showMethodSwitcher) {
            AppEnv.getString("account_create")
        } else {
            when (method) {
                AccountMethod.OFFLINE -> AppEnv.getString("account_create_offline")
                AccountMethod.MICROSOFT -> AppEnv.getString("account_create_microsoft")
                AccountMethod.EXTERNAL -> AppEnv.getString("account_create_external")
            }
        }

    val serverName: String
        get() = externalServer?.name ?: AppEnv.getString("account_create_server_not_select")

    val homeLink: String?
        get() = externalServer?.links?.get("homepage")

    val registerLink: String?
        get() = externalServer?.links?.get("register")

    fun updateUsername(value: String) {
        if (!loading) username = value
    }

    fun updatePassword(value: String) {
        if (!loading) password = value
    }

    fun selectTab(index: Int) {
        if (!showMethodSwitcher || loading || index == selectedTab) return
        selectedTab = index
        currentFactory = when (index) {
            1 -> Accounts.FACTORY_MICROSOFT
            2 -> Accounts.FACTORY_AUTHLIB_INJECTOR
            else -> Accounts.FACTORY_OFFLINE
        }
        config().setPreferredLoginType(Accounts.getLoginType(currentFactory))
        username = ""
        password = ""
        externalServer = initialServer(currentFactory)
    }

    fun openHome() {
        homeLink?.let { host.openLink(it) }
    }

    fun openRegister() {
        registerLink?.let { host.openLink(it) }
    }

    fun login() {
        if (loading || disposed) return
        loading = true
        val factory = currentFactory
        val currentMethod = methodOf(factory)
        val usernameInput: String?
        val passwordInput: String?
        val additionalData: Any?
        try {
            when (currentMethod) {
                AccountMethod.OFFLINE -> {
                    if (username.isBlank()) throw IllegalStateException(AppEnv.getString("account_create_alert"))
                    usernameInput = username
                    passwordInput = null
                    additionalData = null
                }
                AccountMethod.MICROSOFT -> {
                    usernameInput = null
                    passwordInput = null
                    additionalData = null
                }
                AccountMethod.EXTERNAL -> {
                    if (username.isBlank() || password.isBlank()) {
                        throw IllegalStateException(AppEnv.getString("account_create_alert"))
                    }
                    val server = externalServer
                        ?: throw IllegalStateException(AppEnv.getString("account_create_server_not_select"))
                    usernameInput = username
                    passwordInput = password
                    additionalData = server
                }
            }
        } catch (e: IllegalStateException) {
            loading = false
            AppEnv.showToast(e.message ?: AppEnv.getString("account_create_alert"))
            return
        }

        val offlineNameInvalid = currentMethod == AccountMethod.OFFLINE &&
            usernameInput != null && !USERNAME_CHECKER_PATTERN.matcher(usernameInput).matches()
        if (offlineNameInvalid) {
            host.showWarning(
                AppEnv.getString("message_warning"),
                AppEnv.getString("account_methods_offline_name_invalid"),
                onConfirm = { startCreate(factory, usernameInput, passwordInput, additionalData) },
                onCancel = { loading = false }
            )
        } else {
            startCreate(factory, usernameInput, passwordInput, additionalData)
        }
    }

    private fun startCreate(
        factory: AccountFactory<*>,
        username: String?,
        password: String?,
        additionalData: Any?
    ) {
        val selector = host.createCharacterSelector()
        loginTask = Task.supplyAsync(Callable<Account> {
            val created = factory.create(selector, username, password, null, additionalData)
            created ?: throw IllegalStateException("Account creation returned null")
        }).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallbackWithResult<Account> { account, exception ->
                loading = false
                if (exception == null && account != null) {
                    val list = Accounts.getAccounts()
                    val oldIndex = list.indexOf(account)
                    if (oldIndex == -1) {
                        list.add(account)
                    } else {
                        list.removeAt(oldIndex)
                        list.add(oldIndex, account)
                    }
                    Accounts.setSelectedAccount(account)
                    host.onAccountCreated(account)
                    onDismiss()
                } else {
                    val error = exception ?: RuntimeException("Account creation failed")
                    if (error is NoSelectedCharacterException) {
                        onDismiss()
                    } else if (!disposed) {
                        host.showError(error)
                    }
                }
            }
        ).executor(true)
    }

    fun cancel() {
        loginTask?.cancel()
        onDismiss()
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        Accounts.OAUTH_CALLBACK.onGrantDeviceCode.unregister(deviceCodeListener)
    }

    companion object {
        private val USERNAME_CHECKER_PATTERN = Pattern.compile("^[A-Za-z0-9_]+$")

        private fun methodOf(factory: AccountFactory<*>): AccountMethod {
            return when (factory) {
                is OfflineAccountFactory -> AccountMethod.OFFLINE
                is MicrosoftAccountFactory -> AccountMethod.MICROSOFT
                is AuthlibInjectorAccountFactory, is BoundAuthlibInjectorAccountFactory -> AccountMethod.EXTERNAL
                else -> AccountMethod.OFFLINE
            }
        }

        private fun tabIndex(method: AccountMethod): Int {
            return when (method) {
                AccountMethod.OFFLINE -> 0
                AccountMethod.MICROSOFT -> 1
                AccountMethod.EXTERNAL -> 2
            }
        }

        private fun initialServer(factory: AccountFactory<*>): AuthlibInjectorServer? {
            return when (factory) {
                is BoundAuthlibInjectorAccountFactory -> factory.server
                is AuthlibInjectorAccountFactory -> config().getAuthlibInjectorServers().firstOrNull()
                else -> null
            }
        }
    }
}

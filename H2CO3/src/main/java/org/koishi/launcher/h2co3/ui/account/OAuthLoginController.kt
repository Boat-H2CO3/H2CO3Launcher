package org.koishi.launcher.h2co3.ui.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.game.OAuthServer
import org.koishi.launcher.h2co3.setting.Accounts
import org.koishi.launcher.h2co3core.auth.AuthInfo
import org.koishi.launcher.h2co3core.auth.OAuthAccount
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.Logging.LOG
import java.util.concurrent.Callable
import java.util.function.Consumer
import java.util.logging.Level

interface OAuthLoginHost {
    fun copyText(text: String)
    fun showError(exception: Exception)
}

/**
 * State and actions for the OAuth re-login dialog. Listens for the OAuth
 * device code event and copies the user code to the clipboard.
 */
class OAuthLoginController(
    private val account: OAuthAccount,
    private val host: OAuthLoginHost,
    private val onSuccess: (AuthInfo) -> Unit,
    private val onFailed: () -> Unit
) {
    var loading by mutableStateOf(false)
        private set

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

    fun login() {
        if (loading || disposed) return
        loading = true
        Task.supplyAsync(Callable {
            account.logInWhenCredentialsExpired()
        }).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallbackWithResult<AuthInfo> { authInfo, exception ->
                loading = false
                if (exception == null && authInfo != null) {
                    onSuccess(authInfo)
                } else {
                    val error = exception ?: RuntimeException("Failed to login when credentials expired")
                    LOG.log(Level.INFO, "Failed to login when credentials expired: $account", error)
                    if (!disposed) {
                        host.showError(error)
                    }
                }
            }
        ).start()
    }

    fun cancel() {
        if (!loading) {
            onFailed()
        }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        Accounts.OAUTH_CALLBACK.onGrantDeviceCode.unregister(deviceCodeListener)
    }
}

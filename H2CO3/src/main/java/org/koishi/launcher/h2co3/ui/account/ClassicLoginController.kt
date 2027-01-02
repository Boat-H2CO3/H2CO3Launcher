package org.koishi.launcher.h2co3.ui.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.auth.AuthInfo
import org.koishi.launcher.h2co3core.auth.ClassicAccount
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.Logging.LOG
import java.util.concurrent.Callable
import java.util.logging.Level

interface ClassicLoginHost {
    fun showError(exception: Exception)
}

/**
 * State and actions for the password-based re-login dialog used when a classic
 * (Yggdrasil / authlib-injector) account credential has expired.
 */
class ClassicLoginController(
    private val account: ClassicAccount,
    private val host: ClassicLoginHost,
    private val onSuccess: (AuthInfo) -> Unit,
    private val onFailed: () -> Unit
) {
    val username: String
        get() = account.username

    var password by mutableStateOf("")
        private set
    var loading by mutableStateOf(false)
        private set

    private var disposed = false

    fun updatePassword(value: String) {
        if (!loading) password = value
    }

    fun login() {
        if (loading || disposed) return
        if (password.isBlank()) {
            AppEnv.showToast(AppEnv.getString("account_create_alert"))
            return
        }
        loading = true
        Task.supplyAsync(Callable {
            account.logInWithPassword(password)
        }).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallbackWithResult<AuthInfo> { authInfo, exception ->
                loading = false
                if (exception == null && authInfo != null) {
                    onSuccess(authInfo)
                } else if (!disposed) {
                    val error = exception ?: RuntimeException("Failed to login with password")
                    LOG.log(Level.INFO, "Failed to login with password: $account", error)
                    host.showError(error)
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
        disposed = true
    }
}

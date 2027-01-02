package org.koishi.launcher.h2co3.ui.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.auth.authlibinjector.AuthlibInjectorServer
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.Logging.LOG
import java.io.IOException
import java.util.concurrent.Callable
import java.util.logging.Level
import javax.net.ssl.SSLException

interface AddAuthServerHost {
    fun addServer(server: AuthlibInjectorServer)
    fun showError(message: String)
}

/**
 * Two-step authlib-injector server dialog state: enter URL, resolve metadata,
 * then confirm and add the server.
 */
class AddAuthServerController(
    private val host: AddAuthServerHost
) {
    var url by mutableStateOf("")
        private set
    var step by mutableIntStateOf(0)
        private set
    var loading by mutableStateOf(false)
        private set
    var resolvedUrl by mutableStateOf("")
        private set
    var resolvedName by mutableStateOf("")
        private set

    private var server: AuthlibInjectorServer? = null

    fun updateUrl(value: String) {
        if (!loading) {
            url = value
        }
    }

    fun resolve() {
        if (loading) return
        val input = url
        loading = true
        Task.supplyAsync(Callable {
            AuthlibInjectorServer.locateServer(input)
        }).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallbackWithResult<AuthlibInjectorServer> { result, exception ->
                loading = false
                if (exception == null && result != null) {
                    server = result
                    resolvedName = result.name
                    resolvedUrl = result.url
                    step = 1
                } else {
                    LOG.log(Level.WARNING, "Failed to resolve auth server: $input", exception)
                    host.showError(resolveFetchExceptionMessage(exception))
                }
            }
        ).start()
    }

    fun back() {
        if (!loading) {
            step = 0
        }
    }

    fun confirm() {
        server?.let { host.addServer(it) }
    }

    private fun resolveFetchExceptionMessage(exception: Exception?): String {
        return when (exception) {
            is SSLException -> AppEnv.getString("account_failed_ssl")
            is IOException -> AppEnv.getString("account_failed_connect_injector_server")
            else -> if (exception != null) {
                "${exception.javaClass.name}: ${exception.localizedMessage}"
            } else {
                ""
            }
        }
    }
}

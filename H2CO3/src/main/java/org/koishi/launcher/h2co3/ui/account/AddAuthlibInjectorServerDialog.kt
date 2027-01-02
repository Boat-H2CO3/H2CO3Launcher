package org.koishi.launcher.h2co3.ui.account

import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import android.content.Context
import org.koishi.launcher.h2co3.account.AddAuthServerController
import org.koishi.launcher.h2co3.account.AddAuthServerDialogScreen
import org.koishi.launcher.h2co3.account.AddAuthServerHost
import org.koishi.launcher.h2co3.setting.ConfigHolder.config
import org.koishi.launcher.h2co3core.auth.authlibinjector.AuthlibInjectorServer
import org.koishi.launcher.h2co3core.message.H2CO3MessageManager
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools

/**
 * Compose replacement for the legacy authlib-injector server add dialog.
 */
class AddAuthlibInjectorServerDialog(
    context: Context
) : H2CO3ComposeDialog(context), AddAuthServerHost {

    private lateinit var controller: AddAuthServerController

    init {
        setCancelable(false)
        controller = AddAuthServerController(this)
        setDialogContent {
                AddAuthServerDialogScreen(
                    controller = controller,
                    onDismiss = { dismiss() }
                )
        }
    }

    override fun addServer(server: AuthlibInjectorServer) {
        if (!config().getAuthlibInjectorServers().contains(server)) {
            config().getAuthlibInjectorServers().add(server)
        }
    }

    override fun showError(message: String) {
        H2CO3LauncherTools.showMessage(
            H2CO3MessageManager.NotificationItem.Type.ERROR,
            message
        )
    }
}

package org.koishi.launcher.h2co3.ui.main

import android.content.Context
import androidx.compose.runtime.Composable
import org.koishi.launcher.h2co3.main.MainController
import org.koishi.launcher.h2co3.main.MainScreen
import org.koishi.launcher.h2co3.navigation.HomeActions
import org.koishi.launcher.h2co3.navigation.LauncherNavigator
import org.koishi.launcher.h2co3core.auth.Account
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.BaseActivity

/**
 * Compose host for the launcher home tab. Owns the [MainController] and bridges
 * legacy dialogs and account actions to it through [HomeActions].
 */
class MainTabHost(context: Context) : HomeActions {

    private val host = LegacyMainHost(context as BaseActivity)
    private val controller = MainController(context, host)

    init {
        controller.initialize()
        LauncherNavigator.Default.homeActions = this
    }

    fun onStart() {
        refresh().start()
    }

    fun onDestroy() {
        controller.dispose()
        if (LauncherNavigator.Default.homeActions === this) {
            LauncherNavigator.Default.homeActions = null
        }
    }

    fun refresh(vararg param: Any?): Task<*> {
        return Task.runAsync { }
    }

    fun showVersionDialog() {
        host.showVersionDialog()
    }

    override fun refreshHome() {
        refresh().start()
    }

    override fun refreshProfile() {
        host.refreshProfile()
    }

    override fun refreshAvatar(account: Account) {
        controller.refreshAvatar(account)
    }

    @Composable
    fun Content() {
        MainScreen(controller = controller)
    }
}
package org.koishi.launcher.h2co3.ui.main

import android.content.Context
import androidx.compose.runtime.Composable
import org.koishi.launcher.h2co3.main.MainController
import org.koishi.launcher.h2co3.main.MainScreen
import org.koishi.launcher.h2co3core.auth.Account
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.BaseActivity
import java.lang.ref.WeakReference

/**
 * Compose host for the launcher home tab. Owns the [MainController] and bridges
 * legacy dialogs and account actions to it.
 */
class MainTabHost(context: Context) {

    private val host = LegacyMainHost(context as BaseActivity)
    private val controller = MainController(context, host)

    init {
        instance = WeakReference(this)
        controller.initialize()
    }

    fun onStart() {
        refresh().start()
    }

    fun onDestroy() {
        controller.dispose()
        if (instance?.get() === this) {
            instance = null
        }
    }

    fun refresh(vararg param: Any?): Task<*> {
        return Task.runAsync { }
    }

    fun showVersionDialog() {
        host.showVersionDialog()
    }

    fun refreshProfile() {
        host.refreshProfile()
    }

    fun refreshAvatar(account: Account) {
        controller.refreshAvatar(account)
    }

    @Composable
    fun Content() {
        MainScreen(controller = controller)
    }

    companion object {
        private var instance: WeakReference<MainTabHost>? = null

        @JvmStatic
        fun getInstance(): MainTabHost? = instance?.get()
    }
}

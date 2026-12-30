package org.koishi.launcher.h2co3.ui.main

import android.content.Context
import org.koishi.launcher.h2co3.main.MainController
import org.koishi.launcher.h2co3.main.MainScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.auth.Account
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonUI
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.lang.ref.WeakReference

private class MainDeps(
    val host: LegacyMainHost,
    val controller: MainController
)

/**
 * Compose implementation of the launcher main screen.
 *
 * The legacy page framework still owns navigation and animations; this class
 * bridges UIManager, AccountListItem and legacy dialogs to [MainController].
 */
class MainUI private constructor(
    context: Context,
    parent: H2CO3LauncherUILayout,
    private val deps: MainDeps
) : H2CO3LauncherCommonUI(
    context,
    parent,
    ComposePage.createView(context) {
        MainScreen(controller = deps.controller)
    }
) {
    init {
        instance = WeakReference(this)
        deps.host.initialize()
        deps.controller.initialize()
    }

    constructor(context: Context, parent: H2CO3LauncherUILayout) : this(
        context,
        parent,
        createDeps(context)
    )

    override fun onStart() {
        super.onStart()
        addLoadingCallback { refresh().start() }
    }

    override fun onDestroy() {
        deps.controller.dispose()
        super.onDestroy()
    }

    override fun refresh(vararg param: Any?): Task<*> {
        addLoadingCallback { deps.host.refreshAccountList() }
        return Task.runAsync { }
    }

    fun showVersionDialog() {
        deps.host.showVersionDialog()
    }

    fun refreshProfile() {
        deps.host.refreshProfile()
    }

    fun refreshAvatar(account: Account) {
        deps.controller.refreshAvatar(account)
    }

    companion object {
        private var instance: WeakReference<MainUI>? = null

        @JvmStatic
        fun getInstance(): MainUI? = instance?.get()

        private fun createDeps(context: Context): MainDeps {
            val host = LegacyMainHost(context as BaseActivity)
            return MainDeps(host, MainController(context, host))
        }
    }
}

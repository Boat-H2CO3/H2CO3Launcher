package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.ModpackTypeSelectionController
import org.koishi.launcher.h2co3.manage.ModpackTypeSelectionHost
import org.koishi.launcher.h2co3.manage.ModpackTypeSelectionScreen
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private class ModpackTypeSelectionDeps(
    val controller: ModpackTypeSelectionController
)

/**
 * Compose replacement for the legacy modpack export type selection temp page.
 */
class ModpackTypeSelectionPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: ModpackTypeSelectionDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        ModpackTypeSelectionScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        profile: Profile,
        version: String
    ) : this(
        context,
        id,
        parent,
        createDeps(context, parent, profile, version)
    )

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }

    companion object {
        const val MODPACK_TYPE_MCBBS = ModpackTypeSelectionHost.TYPE_MCBBS
        const val MODPACK_TYPE_MULTIMC = ModpackTypeSelectionHost.TYPE_MULTIMC
        const val MODPACK_TYPE_SERVER = ModpackTypeSelectionHost.TYPE_SERVER

        private fun createDeps(
            context: Context,
            parent: H2CO3LauncherUILayout,
            profile: Profile,
            version: String
        ): ModpackTypeSelectionDeps {
            val activity = context as BaseActivity
            val host = LegacyModpackTypeSelectionHost(activity, parent, profile, version)
            return ModpackTypeSelectionDeps(ModpackTypeSelectionController(host))
        }
    }
}

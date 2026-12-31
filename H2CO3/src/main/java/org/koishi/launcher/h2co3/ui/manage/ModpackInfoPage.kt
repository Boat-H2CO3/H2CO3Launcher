package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.ModpackInfoController
import org.koishi.launcher.h2co3.manage.ModpackInfoOptions
import org.koishi.launcher.h2co3.manage.ModpackInfoScreen
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.mod.ModpackExportInfo
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private class ModpackInfoDeps(
    val controller: ModpackInfoController
)

/**
 * Compose replacement for the legacy modpack export info temp page.
 */
class ModpackInfoPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: ModpackInfoDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        ModpackInfoScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        profile: Profile,
        version: String,
        type: String,
        options: ModpackExportInfo.Options
    ) : this(
        context,
        id,
        parent,
        createDeps(context, parent, profile, version, type, options)
    )

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }

    companion object {
        private fun createDeps(
            context: Context,
            parent: H2CO3LauncherUILayout,
            profile: Profile,
            version: String,
            type: String,
            options: ModpackExportInfo.Options
        ): ModpackInfoDeps {
            val activity = context as BaseActivity
            val host = LegacyModpackInfoHost(activity, parent, profile, version, type)
            return ModpackInfoDeps(ModpackInfoController(host, ModpackInfoOptions.from(options)))
        }
    }
}

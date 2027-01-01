package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import org.koishi.launcher.h2co3.download.ModpackInstallScreen
import org.koishi.launcher.h2co3.download.ModpackInstallSource
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.mod.server.ServerModpackManifest
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

/**
 * Compose replacement for the legacy remote modpack import page.
 */
class RemoteModpackPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: ModpackInstallDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        ModpackInstallScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        profile: Profile,
        updateVersion: String?,
        manifest: ServerModpackManifest
    ) : this(
        context,
        id,
        parent,
        createModpackInstallDeps(
            context,
            profile,
            updateVersion,
            ModpackInstallSource.Remote(manifest)
        ) { org.koishi.launcher.h2co3.ui.manage.ManagePageManager.instance?.dismissCurrentTempPage() }
    )

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }

    override fun onDestroy() {
        deps.controller.dispose()
        super.onDestroy()
    }
}

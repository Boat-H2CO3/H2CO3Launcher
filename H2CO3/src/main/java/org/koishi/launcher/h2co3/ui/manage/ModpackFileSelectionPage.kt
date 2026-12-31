package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.ModpackFileSelectionController
import org.koishi.launcher.h2co3.manage.ModpackFileSelectionScreen
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.mod.ModAdviser
import org.koishi.launcher.h2co3core.mod.ModpackExportInfo
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.File

private class ModpackFileSelectionDeps(
    val controller: ModpackFileSelectionController
)

/**
 * Compose replacement for the legacy modpack export file selection temp page.
 */
class ModpackFileSelectionPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: ModpackFileSelectionDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        ModpackFileSelectionScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        profile: Profile,
        version: String,
        type: String,
        adviser: ModAdviser,
        exportInfo: ModpackExportInfo,
        file: File
    ) : this(
        context,
        id,
        parent,
        createDeps(context, parent, profile, version, type, adviser, exportInfo, file)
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
            adviser: ModAdviser,
            exportInfo: ModpackExportInfo,
            file: File
        ): ModpackFileSelectionDeps {
            val activity = context as BaseActivity
            val host = LegacyModpackFileSelectionHost(activity, parent, profile, version)
            return ModpackFileSelectionDeps(
                ModpackFileSelectionController(host, version, type, adviser, exportInfo, file)
            )
        }
    }
}

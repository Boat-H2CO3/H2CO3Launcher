package org.koishi.launcher.h2co3.ui.setting

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.koishi.launcher.h2co3.settings.HelpController
import org.koishi.launcher.h2co3.settings.HelpHost
import org.koishi.launcher.h2co3.settings.HelpScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private class HelpPageHost(
    private val context: Context
) : HelpHost {
    override fun openLink(url: String) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

private class HelpPageDeps(
    val controller: HelpController
)

private fun createHelpPageDeps(context: Context): HelpPageDeps {
    return HelpPageDeps(HelpController(context, HelpPageHost(context)))
}

class HelpPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    deps: HelpPageDeps
) : H2CO3LauncherCommonPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        HelpScreen(controller = deps.controller)
    }
) {
    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout
    ) : this(context, id, parent, createHelpPageDeps(context))

    override fun refresh(vararg param: Any?): Task<*>? = null
}

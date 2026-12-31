package org.koishi.launcher.h2co3.ui.setting

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.koishi.launcher.h2co3.settings.AboutController
import org.koishi.launcher.h2co3.settings.AboutHost
import org.koishi.launcher.h2co3.settings.AboutScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private class AboutPageHost(
    private val context: Context
) : AboutHost {
    override fun openLink(url: String) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

private class AboutPageDeps(
    val controller: AboutController
)

private fun createAboutPageDeps(context: Context): AboutPageDeps {
    return AboutPageDeps(AboutController(AboutPageHost(context)))
}

class AboutPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    deps: AboutPageDeps
) : H2CO3LauncherCommonPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        AboutScreen(controller = deps.controller)
    }
) {
    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout
    ) : this(context, id, parent, createAboutPageDeps(context))

    override fun refresh(vararg param: Any?): Task<*>? = null
}

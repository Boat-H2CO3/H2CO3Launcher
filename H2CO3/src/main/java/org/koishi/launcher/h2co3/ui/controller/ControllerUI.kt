package org.koishi.launcher.h2co3.ui.controller

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.koishi.launcher.h2co3.controller.ControllerDownloadController
import org.koishi.launcher.h2co3.controller.ControllerDownloadScreen
import org.koishi.launcher.h2co3.controller.ControllerManageController
import org.koishi.launcher.h2co3.controller.ControllerManageScreen
import org.koishi.launcher.h2co3.controller.ControllerRepoController
import org.koishi.launcher.h2co3.controller.ControllerRepoScreen
import org.koishi.launcher.h2co3.controller.ControllerShellScreen
import org.koishi.launcher.h2co3.controller.ControllerUploadController
import org.koishi.launcher.h2co3.controller.ControllerUploadScreen
import org.koishi.launcher.h2co3.setting.Controller
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonUI
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private sealed interface ControllerRoute {
    data object Manage : ControllerRoute
    data class Repo(val controller: ControllerRepoController) : ControllerRoute
    data class Download(val controller: ControllerDownloadController) : ControllerRoute
    data class Upload(val controller: ControllerUploadController) : ControllerRoute
}

private class ControllerUIHost(
    private val context: Context
) {
    private val routes = mutableStateListOf<ControllerRoute>()
    private var repoController: ControllerRepoController? = null

    private val manageController: ControllerManageController by lazy {
        createControllerManageController(
            context = context as Activity,
            openRepository = { openRepository() },
            uploadController = { controller -> openUpload(controller) }
        ).also { it.loadIfNeeded() }
    }

    private fun openRepository() {
        if (routes.lastOrNull() is ControllerRoute.Repo) return
        val controller = repoController ?: createControllerRepoController(
            context = context,
            manageController = { manageController },
            openDetail = { routes.add(ControllerRoute.Download(it)) }
        ).also {
            it.search()
            it.observeControllers()
        }.also { repoController = it }
        routes.add(ControllerRoute.Repo(controller))
    }

    private fun openUpload(controller: Controller) {
        routes.add(
            ControllerRoute.Upload(createControllerUploadController(context, controller))
        )
    }

    fun onBackPressed(): Boolean {
        if (routes.isEmpty()) return false
        routes.removeAt(routes.lastIndex)
        return true
    }

    @androidx.compose.runtime.Composable
    fun Content() {
        ControllerShellScreen {
            when (val route = routes.lastOrNull() ?: ControllerRoute.Manage) {
                ControllerRoute.Manage -> ControllerManageScreen(controller = manageController)
                is ControllerRoute.Repo -> ControllerRepoScreen(controller = route.controller)
                is ControllerRoute.Download -> ControllerDownloadScreen(controller = route.controller)
                is ControllerRoute.Upload -> ControllerUploadScreen(controller = route.controller)
            }
        }
    }
}

/**
 * Compose controller tab: the manage root page and repo/detail/upload routes
 * are rendered directly by Compose without the legacy page manager container.
 */
class ControllerUI private constructor(
    context: Context,
    parent: H2CO3LauncherUILayout,
    private val host: ControllerUIHost
) : H2CO3LauncherCommonUI(
    context,
    parent,
    ComposePage.createView(context) {
        host.Content()
    }
) {

    constructor(context: Context, parent: H2CO3LauncherUILayout) : this(
        context,
        parent,
        ControllerUIHost(context)
    )

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onBackPressed() {
        if (!host.onBackPressed()) {
            super.onBackPressed()
        }
    }
}

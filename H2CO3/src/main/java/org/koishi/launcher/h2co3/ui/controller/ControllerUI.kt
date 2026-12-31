package org.koishi.launcher.h2co3.ui.controller

import android.content.Context
import org.koishi.launcher.h2co3.controller.ControllerShellScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonUI
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private class ControllerUIHost(
    private val context: Context
) {
    val container = H2CO3LauncherUILayout(context)
    var pageManager: ControllerPageManager? = null
        private set

    fun initPages() {
        pageManager = ControllerPageManager(
            context,
            container,
            ControllerPageManager.PAGE_ID_CONTROLLER_MANAGER,
            null
        )
    }

    fun onBackPressed(): Boolean {
        val manager = pageManager ?: return false
        if (manager.canReturn()) {
            manager.dismissCurrentTempPage()
            return true
        }
        if (manager.currentPage is ControllerRepoPage) {
            manager.switchPage(ControllerPageManager.PAGE_ID_CONTROLLER_MANAGER)
            return true
        }
        return false
    }
}

/**
 * Compose shell for the controller tab: hosts the legacy page manager
 * container with the Compose controller manage page and legacy repo/temp pages.
 */
class ControllerUI private constructor(
    context: Context,
    parent: H2CO3LauncherUILayout,
    private val host: ControllerUIHost
) : H2CO3LauncherCommonUI(
    context,
    parent,
    ComposePage.createView(context) {
        ControllerShellScreen(containerView = host.container)
    }
) {

    constructor(context: Context, parent: H2CO3LauncherUILayout) : this(
        context,
        parent,
        ControllerUIHost(context)
    )

    init {
        host.initPages()
    }

    val pageManager: ControllerPageManager?
        get() = host.pageManager

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onBackPressed() {
        if (!host.onBackPressed()) {
            super.onBackPressed()
        }
    }

    override fun onPause() {
        super.onPause()
        host.pageManager?.onPause()
    }

    override fun onResume() {
        super.onResume()
        host.pageManager?.onResume()
    }
}

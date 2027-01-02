package org.koishi.launcher.h2co3.ui.controller

import org.koishi.launcher.h2co3.setting.Controller

interface ControllerUploadHost {
    fun joinQQGroup()

    fun openShareDialog()
}

/**
 * State and actions for the controller upload temp page.
 */
class ControllerUploadController(
    private val host: ControllerUploadHost,
    controller: Controller
) {
    val name: String = controller.getName().orEmpty()
    val version: String = controller.getVersion().orEmpty()
    val description: String = controller.getDescription().orEmpty()

    fun joinQQGroup() {
        host.joinQQGroup()
    }

    fun share() {
        host.openShareDialog()
    }
}

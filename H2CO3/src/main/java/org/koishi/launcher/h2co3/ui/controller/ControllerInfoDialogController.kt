package org.koishi.launcher.h2co3.ui.controller

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.setting.Controller
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.util.platform.OperatingSystem

/**
 * Form state and submit validation for the controller metadata dialog.
 */
class ControllerInfoDialogController(
    private val create: Boolean,
    initial: Controller,
    private val onPositive: (Controller) -> Unit,
    private val onDismiss: () -> Unit
) {
    var name by mutableStateOf(initial.getName().orEmpty())
    var version by mutableStateOf(initial.getVersion().orEmpty())
    var versionCode by mutableStateOf(initial.getVersionCode().toString())
    var author by mutableStateOf(initial.getAuthor().orEmpty())
    var description by mutableStateOf(initial.getDescription().orEmpty())
    var moreInfo by mutableStateOf(false)

    private val originalId: String = initial.getId()
    private val originalAuthor: String = initial.getAuthor().orEmpty()
    private val controllerVersion: Int = initial.getControllerVersion()

    val title: String = AppEnv.getString(if (create) "control_create" else "control_info_edit")

    fun submit() {
        if (!OperatingSystem.isNameValid(name) || name == "Error") {
            AppEnv.showToast(AppEnv.getString("control_info_name_invalid"))
            return
        }
        val id = if (author != originalAuthor) Controller.generateRandomId() else originalId
        val code = if (versionCode.isBlank()) 1 else versionCode.toIntOrNull() ?: 1
        val controller = Controller(
            id,
            name,
            version,
            code,
            author,
            description,
            controllerVersion
        )
        onPositive(controller)
        onDismiss()
    }

    fun cancel() {
        onDismiss()
    }
}

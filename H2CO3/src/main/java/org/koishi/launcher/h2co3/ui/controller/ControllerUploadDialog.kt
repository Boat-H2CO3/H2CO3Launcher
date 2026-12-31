package org.koishi.launcher.h2co3.ui.controller

import android.app.Activity
import android.content.Context
import org.koishi.launcher.h2co3.controller.ControllerUploadDialogController
import org.koishi.launcher.h2co3.controller.ControllerUploadDialogScreen
import org.koishi.launcher.h2co3.setting.Controller
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.util.RequestCodes
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.browser.options.SelectionMode
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Compose replacement for the legacy controller upload/share dialog.
 */
class ControllerUploadDialog(
    context: Context,
    private val activity: Activity,
    controller: Controller,
    private val callback: Callback
) : H2CO3LauncherDialog(context) {

    private lateinit var state: ControllerUploadDialogController

    init {
        setCancelable(false)
        state = ControllerUploadDialogController(
            initial = controller,
            onPickIcon = { pickIcon() },
            onPickScreenshots = { pickScreenshots() },
            onShare = { name, author, intro, description, lang, devices, screenshots, iconPath ->
                callback.onPositive(
                    name,
                    author,
                    intro,
                    description,
                    lang,
                    devices,
                    screenshots,
                    iconPath
                )
            }
        )
        setContentView(
            ComposePage.createDialogView(this) {
                ControllerUploadDialogScreen(
                    controller = state,
                    onCancel = { dismiss() }
                )
            }
        )
    }

    private fun pickIcon() {
        val builder = FileBrowser.Builder(this.context)
        builder.setExternalSelection(false)
        builder.setLibMode(LibMode.FILE_CHOOSER)
        builder.setSelectionMode(SelectionMode.SINGLE_SELECTION)
        builder.setSuffix(arrayListOf("png"))
        builder.create().browse(activity, RequestCodes.SELECT_CONTROLLER_ICON_CODE) { requestCode, resultCode, data ->
            if (requestCode == RequestCodes.SELECT_CONTROLLER_ICON_CODE &&
                resultCode == Activity.RESULT_OK && data != null
            ) {
                val results = FileBrowser.getSelectedFiles(data)
                if (results.size == 1) {
                    state.updateIcon(results[0])
                }
            }
        }
    }

    private fun pickScreenshots() {
        val builder = FileBrowser.Builder(this.context)
        builder.setExternalSelection(false)
        builder.setLibMode(LibMode.FILE_CHOOSER)
        builder.setSelectionMode(SelectionMode.MULTIPLE_SELECTION)
        builder.setSuffix(arrayListOf("png"))
        builder.create().browse(activity, RequestCodes.SELECT_CONTROLLER_SCREENSHOT_CODE) { requestCode, resultCode, data ->
            if (requestCode == RequestCodes.SELECT_CONTROLLER_SCREENSHOT_CODE &&
                resultCode == Activity.RESULT_OK && data != null
            ) {
                val results = FileBrowser.getSelectedFiles(data)
                if (!results.isEmpty()) {
                    state.addScreenshots(results)
                }
            }
        }
    }

    fun interface Callback {
        fun onPositive(
            name: String,
            author: String,
            intro: String,
            description: String,
            lang: String,
            devices: ArrayList<Int>,
            screenshots: ArrayList<String>,
            iconPath: String
        )
    }
}

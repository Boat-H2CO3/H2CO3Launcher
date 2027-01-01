package org.koishi.launcher.h2co3.ui.controller

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.FileProvider
import com.google.gson.GsonBuilder
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.activity.ControllerActivity
import org.koishi.launcher.h2co3.controller.ControllerManageController
import org.koishi.launcher.h2co3.controller.ControllerManageHost
import org.koishi.launcher.h2co3.controller.ControllerManageScreen
import org.koishi.launcher.h2co3.setting.Controller
import org.koishi.launcher.h2co3.setting.Controllers
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.PageManager
import org.koishi.launcher.h2co3.ui.ComposeAlertDialog
import org.koishi.launcher.h2co3.ui.UIManager
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3.util.RequestCodes
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3core.util.io.FileUtils
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.browser.options.SelectionMode
import org.koishi.launcher.h2co3library.component.ResultListener
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.File
import java.io.IOException
import java.util.logging.Level

private class ControllerManagePageHost(
    private val activity: Activity,
    private val parent: H2CO3LauncherUILayout
) : ControllerManageHost {
    override fun importController(onLoaded: (Controller) -> Unit) {
        val builder = FileBrowser.Builder(activity)
        builder.setLibMode(LibMode.FILE_CHOOSER)
        builder.setSelectionMode(SelectionMode.SINGLE_SELECTION)
        val suffix = ArrayList<String>()
        suffix.add(".json")
        builder.setSuffix(suffix)
        builder.setTitle(activity.getString(R.string.control_import))
        builder.create().browse(
            activity,
            RequestCodes.SELECT_CONTROLLER_CODE,
            ResultListener.Listener { requestCode, resultCode, data ->
                if (requestCode == RequestCodes.SELECT_CONTROLLER_CODE &&
                    resultCode == Activity.RESULT_OK &&
                    data != null
                ) {
                    var path = FileBrowser.getSelectedFiles(data)[0]
                    val uri = Uri.parse(path)
                    if (AndroidUtils.isDocUri(uri)) {
                        path = AndroidUtils.copyFileToDir(
                            activity,
                            uri,
                            File(H2CO3LauncherTools.CACHE_DIR)
                        )
                    }
                    try {
                        val content = FileUtils.readText(File(path))
                        val controller = GsonBuilder()
                            .setPrettyPrinting()
                            .create()
                            .fromJson(content, Controller::class.java)
                        if (controller.getName() == "Error") {
                            Toast.makeText(
                                activity,
                                activity.getString(R.string.control_import_failed),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            onLoaded(controller)
                        }
                    } catch (e: IOException) {
                        Logging.LOG.log(Level.SEVERE, "Failed to import controller", e)
                    }
                }
            }
        )
    }

    override fun createController(onCreated: (Controller) -> Unit) {
        val dialog = ControllerInfoDialog(
            activity,
            true,
            Controller(""),
            ControllerInfoDialog.Callback { controller -> onCreated(controller) }
        )
        dialog.show()
    }

    override fun openRepository() {
        UIManager.instance.controllerUI.pageManager
            ?.switchPage(ControllerPageManager.PAGE_ID_CONTROLLER_REPO)
    }

    override fun uploadController(controller: Controller) {
        val page = ControllerUploadPage(
            activity,
            PageManager.PAGE_ID_TEMP,
            parent,
            controller
        )
        ControllerPageManager.instance?.showTempPage(page)
    }

    override fun shareController(controller: Controller) {
        val intent = Intent(Intent.ACTION_SEND)
        val uri = FileProvider.getUriForFile(
            activity,
            activity.getString(org.koishi.launcher.h2co3library.R.string.file_browser_provider),
            File(H2CO3LauncherTools.CONTROLLER_DIR, controller.getFileName())
        )
        intent.setType(AndroidUtils.getMimeType(H2CO3LauncherTools.CONTROLLER_DIR + "/" + controller.getFileName()))
        intent.putExtra(Intent.EXTRA_STREAM, uri)
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.addCategory(Intent.CATEGORY_DEFAULT)
        activity.startActivity(Intent.createChooser(intent, activity.getString(R.string.control_share)))
    }

    override fun editControllerInfo(controller: Controller, onUpdated: (Controller) -> Unit) {
        val dialog = ControllerInfoDialog(
            activity,
            false,
            controller,
            ControllerInfoDialog.Callback { updated -> onUpdated(updated) }
        )
        dialog.show()
    }

    override fun editController(controller: Controller) {
        val intent = Intent(activity, ControllerActivity::class.java)
        val bundle = Bundle()
        bundle.putString("controller", controller.getId())
        intent.putExtras(bundle)
        activity.startActivity(intent)
    }

    override fun confirmRemove(controller: Controller, onConfirm: () -> Unit) {
        ComposeAlertDialog.show(
            context = activity,
            message = activity.getString(R.string.control_delete),
            title = activity.getString(org.koishi.launcher.h2co3library.R.string.dialog_info),
            positiveText = activity.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive),
            negativeText = activity.getString(org.koishi.launcher.h2co3library.R.string.dialog_negative),
            cancelable = false,
            onPositive = onConfirm
        )
    }
}

private class ControllerManagePageDeps(
    val controller: ControllerManageController
)

private fun createControllerManagePageDeps(
    context: Context,
    parent: H2CO3LauncherUILayout
): ControllerManagePageDeps {
    val activity = context as Activity
    return ControllerManagePageDeps(
        ControllerManageController(ControllerManagePageHost(activity, parent))
    )
}

class ControllerManagePage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: ControllerManagePageDeps
) : H2CO3LauncherCommonPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        ControllerManageScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout
    ) : this(context, id, parent, createControllerManagePageDeps(context, parent))

    init {
        deps.controller.loadIfNeeded()
    }

    fun getSelectedController(): Controller? = deps.controller.getSelectedController()

    fun setSelectedController(controller: Controller?) {
        deps.controller.setSelectedController(controller)
    }

    fun create() {
        deps.controller.loadIfNeeded()
    }

    fun addController(controller: Controller) {
        deps.controller.addController(controller)
    }

    fun removeController(controller: Controller) {
        deps.controller.removeController(controller)
    }

    fun changeControllerInfo(old: Controller, newValue: Controller) {
        deps.controller.changeControllerInfo(old, newValue)
    }

    override fun refresh(vararg param: Any?): Task<*>? = null
}

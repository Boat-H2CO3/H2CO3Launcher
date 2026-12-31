package org.koishi.launcher.h2co3.ui.download

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.widget.Toast
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.ModpackSelectionScreen
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.PageManager
import org.koishi.launcher.h2co3.ui.TaskDialog
import org.koishi.launcher.h2co3.ui.manage.ManagePageManager
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3.util.RequestCodes
import org.koishi.launcher.h2co3.util.TaskCancellationAction
import org.koishi.launcher.h2co3core.mod.server.ServerModpackManifest
import org.koishi.launcher.h2co3core.task.FileDownloadTask
import org.koishi.launcher.h2co3core.task.GetTask
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.task.TaskExecutor
import org.koishi.launcher.h2co3core.util.gson.JsonUtils
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.browser.options.SelectionMode
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.File
import java.io.IOException
import java.net.URL
import java.nio.file.Files
import java.util.function.Consumer

private class ModpackSelectionDeps(
    val handler: ModpackSelectionHandler
)

private class ModpackSelectionHandler(
    private val context: Context,
    private val activity: Activity,
    private val parent: H2CO3LauncherUILayout,
    private val profile: Profile,
    private val updateVersion: String?
) {
    fun chooseLocal() {
        val builder = FileBrowser.Builder(context)
        builder.setLibMode(LibMode.FILE_CHOOSER)
        builder.setSelectionMode(SelectionMode.SINGLE_SELECTION)
        builder.setSuffix(arrayListOf(".zip", ".mrpack"))
        builder.create().browse(activity, RequestCodes.SELECT_MODPACK_CODE) { requestCode, resultCode, data ->
            if (requestCode == RequestCodes.SELECT_MODPACK_CODE &&
                resultCode == Activity.RESULT_OK &&
                data != null
            ) {
                var path: String? = FileBrowser.getSelectedFiles(data)[0]
                val uri = Uri.parse(path)
                if (AndroidUtils.isDocUri(uri)) {
                    path = AndroidUtils.copyFileToDir(activity, uri, File(H2CO3LauncherTools.CACHE_DIR))
                }
                if (path == null) return@browse
                val selectedFile = File(path)
                Schedulers.androidUIThread().execute {
                    openPage(
                        LocalModpackPage(
                            context,
                            PageManager.PAGE_ID_TEMP,
                            parent,
                            R.layout.page_modpack,
                            profile,
                            updateVersion,
                            selectedFile
                        )
                    )
                }
            }
        }
    }

    fun chooseRemote() {
        val dialog = ModpackUrlDialog(context) { urlString ->
            try {
                val url = URL(urlString)
                if (urlString.endsWith("server-manifest.json")) {
                    val taskDialog = createTaskDialog()
                    val executor: TaskExecutor = GetTask(url).whenComplete(
                        Schedulers.androidUIThread(),
                        Task.FinalizedCallbackWithResult<String> { result, e ->
                            val manifest = JsonUtils.fromMaybeMalformedJson(
                                result,
                                ServerModpackManifest::class.java
                            )
                            if (manifest == null) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.modpack_type_server_malformed),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else if (e == null) {
                                openPage(
                                    RemoteModpackPage(
                                        context,
                                        PageManager.PAGE_ID_TEMP,
                                        parent,
                                        R.layout.page_modpack,
                                        profile,
                                        updateVersion,
                                        manifest
                                    )
                                )
                            } else {
                                Toast.makeText(context, e.message, Toast.LENGTH_SHORT).show()
                            }
                        }
                    ).executor()
                    taskDialog.setExecutor(executor)
                    taskDialog.createDialog()
                    executor.start()
                } else {
                    // Otherwise still treat the URL as a modpack zip even if it does not end with ".zip".
                    val modpack = Files.createTempFile("modpack", ".zip")
                    val taskDialog = createTaskDialog()
                    val executor: TaskExecutor = FileDownloadTask(url, modpack.toFile(), null)
                        .whenComplete(Schedulers.androidUIThread()) { e ->
                            if (e == null) {
                                openPage(
                                    LocalModpackPage(
                                        context,
                                        PageManager.PAGE_ID_TEMP,
                                        parent,
                                        R.layout.page_modpack,
                                        profile,
                                        updateVersion,
                                        modpack.toFile()
                                    )
                                )
                            } else {
                                Toast.makeText(context, e.message, Toast.LENGTH_SHORT).show()
                            }
                        }.executor()
                    taskDialog.setExecutor(executor)
                    taskDialog.createDialog()
                    executor.start()
                }
            } catch (e: IOException) {
                Toast.makeText(context, e.message, Toast.LENGTH_SHORT).show()
            }
        }
        dialog.show()
    }

    private fun createTaskDialog(): TaskDialog {
        val taskDialog = TaskDialog(
            context,
            TaskCancellationAction(Consumer<TaskDialog> { d -> d.dismissDialog() })
        )
        taskDialog.setTitle(context.getString(R.string.message_downloading))
        return taskDialog
    }

    private fun openPage(page: H2CO3LauncherTempPage) {
        if (updateVersion == null) {
            DownloadPageManager.instance?.dismissCurrentTempPage()
            DownloadPageManager.instance?.showTempPage(page)
        } else {
            ManagePageManager.instance?.dismissCurrentTempPage()
            ManagePageManager.instance?.showTempPage(page)
        }
    }
}

private fun createModpackSelectionDeps(
    context: Context,
    parent: H2CO3LauncherUILayout,
    profile: Profile,
    updateVersion: String?
): ModpackSelectionDeps {
    val handler = ModpackSelectionHandler(context, context as Activity, parent, profile, updateVersion)
    return ModpackSelectionDeps(handler)
}

/**
 * Compose replacement for the legacy local/remote modpack import chooser.
 */
class ModpackSelectionPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: ModpackSelectionDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        ModpackSelectionScreen(
            onChooseLocal = { deps.handler.chooseLocal() },
            onChooseRemote = { deps.handler.chooseRemote() }
        )
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        profile: Profile,
        updateVersion: String?
    ) : this(context, id, parent, createModpackSelectionDeps(context, parent, profile, updateVersion))

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }
}

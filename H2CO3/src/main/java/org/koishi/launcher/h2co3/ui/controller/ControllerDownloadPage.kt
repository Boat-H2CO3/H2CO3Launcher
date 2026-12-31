package org.koishi.launcher.h2co3.ui.controller

import android.content.Context
import android.widget.Toast
import com.google.gson.GsonBuilder
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.control.download.ControllerIndex
import org.koishi.launcher.h2co3.control.download.ControllerVersion
import org.koishi.launcher.h2co3.controller.ControllerDownloadController
import org.koishi.launcher.h2co3.controller.ControllerDownloadDetail
import org.koishi.launcher.h2co3.controller.ControllerDownloadHeader
import org.koishi.launcher.h2co3.controller.ControllerDownloadHost
import org.koishi.launcher.h2co3.controller.ControllerDownloadScreen
import org.koishi.launcher.h2co3.controller.ControllerDownloadVersion
import org.koishi.launcher.h2co3.setting.Controller
import org.koishi.launcher.h2co3.setting.Controllers
import org.koishi.launcher.h2co3.setting.DownloadProviders
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.TaskDialog
import org.koishi.launcher.h2co3.util.TaskCancellationAction
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools
import org.koishi.launcher.h2co3core.task.FileDownloadTask
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.task.TaskExecutor
import org.koishi.launcher.h2co3core.util.function.ExceptionalConsumer
import org.koishi.launcher.h2co3core.util.function.ExceptionalSupplier
import org.koishi.launcher.h2co3core.util.gson.JsonUtils
import org.koishi.launcher.h2co3core.util.gson.fakefx.factories.JavaFxPropertyTypeAdapterFactory
import org.koishi.launcher.h2co3core.util.io.FileUtils
import org.koishi.launcher.h2co3core.util.io.NetworkUtils
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.function.Consumer

private class LegacyControllerDownloadHost(
    private val context: Context,
    private val source: Int,
    private val index: ControllerIndex
) : ControllerDownloadHost {

    private val url: String =
        (if (source == 0) ControllerRepoPage.CONTROLLER_GITHUB else ControllerRepoPage.CONTROLLER_GIT_CN) +
            "repo_json/" + index.getId() + "/"

    private fun managePage(): ControllerManagePage? =
        ControllerPageManager.instance
            ?.getPageById(ControllerPageManager.PAGE_ID_CONTROLLER_MANAGER) as? ControllerManagePage

    override fun loadDetail(
        onLoaded: (ControllerDownloadDetail) -> Unit,
        onFailed: () -> Unit
    ) {
        val versionUrl = url + "version.json"
        val screenshotUrl = url + "screenshots/"
        Task.supplyAsync(Callable<ControllerVersion> {
            val versionStr = NetworkUtils.doGet(NetworkUtils.toURL(versionUrl))
            JsonUtils.GSON.fromJson(versionStr, ControllerVersion::class.java)
        }).thenAcceptAsync(
            Schedulers.androidUIThread(),
            ExceptionalConsumer<ControllerVersion, Exception> { controllerVersion ->
                val screenshotUrls = ArrayList<String>()
                for (i in 1..controllerVersion.getScreenshot()) {
                    val num = if (i.toString().length == 1) "0$i" else "$i"
                    screenshotUrls.add(screenshotUrl + num + ".png")
                }
                val allDevices = arrayOf(
                    context.getString(R.string.control_download_device_phone),
                    context.getString(R.string.control_download_device_pad),
                    context.getString(R.string.control_download_device_other)
                )
                val devices = ArrayList<String>()
                for (d in index.getDevice()) {
                    if (d in 0..2) {
                        devices.add(allDevices[d])
                    }
                }
                val deviceText = devices.joinToString("  ")
                val history = ArrayList<ControllerDownloadVersion>()
                controllerVersion.getHistory().forEach {
                    history.add(ControllerDownloadVersion(it.getVersionCode(), it.getVersionName()))
                }
                onLoaded(
                    ControllerDownloadDetail(
                        author = controllerVersion.getAuthor().orEmpty(),
                        latestVersionCode = controllerVersion.getLatest().getVersionCode(),
                        latestVersionName = controllerVersion.getLatest().getVersionName().orEmpty(),
                        deviceText = deviceText,
                        description = controllerVersion.getDescription().orEmpty(),
                        screenshotUrls = screenshotUrls,
                        history = history
                    )
                )
            }
        ).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallback { exception ->
                if (exception != null) {
                    onFailed()
                }
            }
        ).start()
    }

    override fun downloadVersion(versionCode: Int) {
        if (Controllers.findControllerById(index.getId()).getId() == index.getId()) {
            val builder = H2CO3LauncherAlertDialog.Builder(context)
            builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT)
            builder.setCancelable(false)
            builder.setMessage(context.getString(R.string.control_download_exist))
            builder.setPositiveButton { downloadFile(versionCode) }
            builder.setNegativeButton(null)
            builder.create().show()
        } else {
            downloadFile(versionCode)
        }
    }

    private fun downloadFile(versionCode: Int) {
        FileUtils.deleteDirectoryQuietly(File(H2CO3LauncherTools.CACHE_DIR + "/control"))
        val downloadUrl = url + "versions/" + versionCode + ".json"
        val destPath = H2CO3LauncherTools.CONTROLLER_DIR + "/" + index.getId() + ".json"
        val cache = H2CO3LauncherTools.CACHE_DIR + "/control/" + index.getId() + ".json"
        val exist = File(destPath).exists()
        val old = if (exist) Controllers.findControllerById(index.getId()) else null
        val taskDialog = TaskDialog(
            context,
            TaskCancellationAction(Consumer<TaskDialog> { dialog -> dialog.dismissDialog() })
        )
        taskDialog.setTitle(context.getString(R.string.message_downloading))
        val executor: TaskExecutor = Task.composeAsync<Void>(
            ExceptionalSupplier<Task<Void>, Exception> {
                if (exist && old != null) {
                    FileUtils.copyFile(File(destPath), File(cache))
                    managePage()?.removeController(old)
                }
                val task = FileDownloadTask(NetworkUtils.toURL(downloadUrl), File(destPath))
                task.setName(index.getName())
                task
            }
        ).whenComplete(
            Schedulers.defaultScheduler(),
            Task.FinalizedCallback { exception ->
                if (exception != null) {
                    if (File(cache).exists()) {
                        FileUtils.copyFile(File(cache), File(destPath))
                        if (old != null) {
                            managePage()?.addController(old)
                        }
                    }
                    Schedulers.androidUIThread().execute {
                        if (exception is CancellationException) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.message_cancelled),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            val builder = H2CO3LauncherAlertDialog.Builder(context)
                            builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT)
                            builder.setCancelable(false)
                            builder.setTitle(context.getString(R.string.install_failed_downloading))
                            builder.setMessage(DownloadProviders.localizeErrorMessage(context, exception))
                            builder.setNegativeButton(
                                context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive),
                                null
                            )
                            builder.create().show()
                        }
                    }
                } else {
                    FileUtils.deleteDirectoryQuietly(File(H2CO3LauncherTools.CACHE_DIR + "/control"))
                    val controller = GsonBuilder()
                        .registerTypeAdapterFactory(JavaFxPropertyTypeAdapterFactory(true, true))
                        .setPrettyPrinting()
                        .create()
                        .fromJson(FileUtils.readText(File(destPath)), Controller::class.java)
                    managePage()?.addController(controller)
                    Schedulers.androidUIThread().execute {
                        Toast.makeText(
                            context,
                            context.getString(R.string.install_success),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        ).executor()
        taskDialog.setExecutor(executor)
        taskDialog.createDialog()
        executor.start()
    }
}

private class ControllerDownloadPageDeps(
    val controller: ControllerDownloadController
)

private fun createControllerDownloadPageDeps(
    context: Context,
    source: Int,
    categories: ArrayList<String>,
    index: ControllerIndex
): ControllerDownloadPageDeps {
    val host = LegacyControllerDownloadHost(context, source, index)
    val url = (if (source == 0) ControllerRepoPage.CONTROLLER_GITHUB else ControllerRepoPage.CONTROLLER_GIT_CN) +
        "repo_json/" + index.getId() + "/"
    val header = ControllerDownloadHeader(
        name = index.getName().orEmpty(),
        categoriesText = categories.joinToString("   "),
        introduction = index.getIntroduction().orEmpty(),
        iconUrl = url + "icon.png"
    )
    return ControllerDownloadPageDeps(ControllerDownloadController(header, host))
}

/**
 * Compose replacement for the legacy controller repository detail/download
 * temp page. Still extends [H2CO3LauncherTempPage] so the temp page stack and
 * animations stay unchanged.
 */
class ControllerDownloadPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: ControllerDownloadPageDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        ControllerDownloadScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        @Suppress("UNUSED_PARAMETER") resId: Int,
        source: Int,
        categories: ArrayList<String>,
        index: ControllerIndex
    ) : this(
        context,
        id,
        parent,
        createControllerDownloadPageDeps(context, source, categories, index)
    )

    init {
        deps.controller.load()
    }

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }
}

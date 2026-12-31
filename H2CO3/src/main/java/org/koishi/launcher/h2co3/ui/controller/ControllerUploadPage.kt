package org.koishi.launcher.h2co3.ui.controller

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import org.koishi.launcher.h2co3.control.download.ControllerIndex
import org.koishi.launcher.h2co3.control.download.ControllerVersion
import org.koishi.launcher.h2co3.controller.ControllerUploadController
import org.koishi.launcher.h2co3.controller.ControllerUploadHost
import org.koishi.launcher.h2co3.controller.ControllerUploadScreen
import org.koishi.launcher.h2co3.setting.Controller
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.ProgressDialog
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3core.util.function.ExceptionalConsumer
import org.koishi.launcher.h2co3core.util.gson.JsonUtils
import org.koishi.launcher.h2co3core.util.io.FileUtils
import org.koishi.launcher.h2co3core.util.io.Zipper
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.concurrent.Callable
import java.util.logging.Level

private const val QQ_GROUP_KEY = "y9zEb5_DHSGdOYyigFdwsNHx9-9kALbX"

private class LegacyControllerUploadHost(
    private val context: Context,
    private val controller: Controller
) : ControllerUploadHost {
    private val activity = context as Activity

    override fun joinQQGroup() {
        joinQQGroup(QQ_GROUP_KEY)
    }

    override fun openShareDialog() {
        val dialog = ControllerUploadDialog(
            context,
            activity,
            controller,
            ControllerUploadDialog.Callback { name, author, intro, description, lang, devices, screenshots, iconPath ->
                share(name, author, intro, description, lang, devices, screenshots, iconPath)
            }
        )
        dialog.show()
    }

    fun joinQQGroup(key: String): Boolean {
        val intent = Intent()
        intent.data = Uri.parse(
            "mqqopensdkapi://bizAgent/qm/qr?url=http%3A%2F%2Fqm.qq.com%2Fcgi-bin%2Fqm%2Fqr%3Ffrom%3Dapp%26p%3Dandroid%26jump_from%3Dwebapi%26k%3D" + key
        )
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun share(
        name: String,
        author: String,
        intro: String,
        description: String,
        lang: String,
        devices: ArrayList<Int>,
        screenshots: ArrayList<String>,
        iconPath: String
    ) {
        val dialog = ProgressDialog(context)
        dialog.show()
        Task.supplyAsync(Callable<String> {
            FileUtils.deleteDirectoryQuietly(
                File(H2CO3LauncherTools.CACHE_DIR + "/control/upload/" + controller.getId())
            )
            val index = ControllerIndex(
                controller.getId(),
                lang,
                name,
                intro,
                devices,
                ArrayList()
            )
            val version = ControllerVersion(
                screenshots.size,
                description,
                author,
                ControllerVersion.VersionInfo(controller.getVersionCode(), controller.getVersion()),
                ArrayList()
            )
            val indexFile = File.createTempFile("index", ".json")
            Files.write(
                indexFile.toPath(),
                JsonUtils.GSON.toJson(index).toByteArray(StandardCharsets.UTF_8)
            )
            val versionFile = File.createTempFile("version", ".json")
            Files.write(
                versionFile.toPath(),
                JsonUtils.GSON.toJson(version).toByteArray(StandardCharsets.UTF_8)
            )

            val uploadDir = H2CO3LauncherTools.CACHE_DIR + "/control/upload/" + controller.getId()
            FileUtils.copyFile(indexFile, File(uploadDir + "/index.json"))
            FileUtils.copyFile(versionFile, File(uploadDir + "/version.json"))
            for (i in 1..screenshots.size) {
                val sp = screenshots[i - 1]
                val num = if (i.toString().length == 1) "0$i" else "$i"
                FileUtils.copyFile(File(sp), File(uploadDir + "/screenshots/" + num + ".png"))
            }
            FileUtils.copyFile(File(iconPath), File(uploadDir + "/icon.png"))
            FileUtils.copyFile(
                File(H2CO3LauncherTools.CONTROLLER_DIR + "/" + controller.getFileName()),
                File(uploadDir + "/versions/" + controller.getVersionCode() + ".json")
            )
            val zip = File(H2CO3LauncherTools.CACHE_DIR + "/control/upload/" + controller.getId() + ".zip").toPath()
            Zipper(zip).use { zipper ->
                zipper.putDirectory(File(uploadDir).toPath(), controller.getId())
            }
            H2CO3LauncherTools.CACHE_DIR + "/control/upload/" + controller.getId() + ".zip"
        }).thenAcceptAsync(
            Schedulers.androidUIThread(),
            ExceptionalConsumer<String, Exception> { s ->
                val intent = Intent(Intent.ACTION_SEND)
                val uri = FileProvider.getUriForFile(
                    context,
                    context.getString(org.koishi.launcher.h2co3library.R.string.file_browser_provider),
                    File(s)
                )
                intent.type = "text/plain"
                intent.putExtra(Intent.EXTRA_STREAM, uri)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                activity.startActivity(
                    Intent.createChooser(
                        intent,
                        context.getString(org.koishi.launcher.h2co3library.R.string.crash_reporter_share)
                    )
                )
            }
        ).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallback { exception ->
                dialog.dismiss()
                if (exception != null) {
                    Logging.LOG.log(
                        Level.SEVERE,
                        "Failed to export controller and its info!",
                        exception.message
                    )
                }
            }
        ).start()
    }
}

private class ControllerUploadPageDeps(
    val controller: ControllerUploadController
)

private fun createControllerUploadPageDeps(
    context: Context,
    controller: Controller
): ControllerUploadPageDeps {
    val host = LegacyControllerUploadHost(context, controller)
    return ControllerUploadPageDeps(ControllerUploadController(host, controller))
}

/**
 * Compose replacement for the legacy controller upload temp page. Still
 * extends [H2CO3LauncherTempPage] so the page manager temp stack and
 * back/dismiss animations stay unchanged.
 */
class ControllerUploadPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: ControllerUploadPageDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        ControllerUploadScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        controller: Controller
    ) : this(
        context,
        id,
        parent,
        createControllerUploadPageDeps(context, controller)
    )

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }
}

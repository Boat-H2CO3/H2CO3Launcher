package org.koishi.launcher.h2co3.upgrade

import android.content.Context
import android.content.Intent
import android.view.WindowManager
import androidx.core.content.FileProvider
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.settings.UpdateDialogContent
import org.koishi.launcher.h2co3.settings.UpdateDialogController
import org.koishi.launcher.h2co3.settings.UpdateDialogHost
import org.koishi.launcher.h2co3.settings.UpdateDialogScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.TaskDialog
import org.koishi.launcher.h2co3.util.TaskCancellationAction
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools
import org.koishi.launcher.h2co3core.task.FileDownloadTask
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.io.NetworkUtils
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog
import java.io.File
import java.util.concurrent.CancellationException
import java.util.function.Consumer

/**
 * Compose replacement for the launcher update dialog.
 *
 * Update details and actions live in :feature-settings; ignore persistence,
 * APK download, installer launch and netdisk link stay in the app layer.
 */
class UpdateDialog(
    context: Context,
    private val version: RemoteVersion
) : H2CO3LauncherDialog(context), UpdateDialogHost {

    private lateinit var controller: UpdateDialogController

    init {
        setCancelable(false)
        val content = UpdateDialogContent(
            versionName = version.versionName,
            date = version.date,
            typeDisplay = version.getDisplayType(context),
            description = version.getDisplayDescription(context)
        )
        controller = UpdateDialogController(host = this, content = content)
        setContentView(
            ComposePage.createDialogView(this) {
                UpdateDialogScreen(controller = controller)
            }
        )
        window?.setLayout(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    override fun ignoreVersion() {
        UpdateChecker.setIgnore(context, version.versionCode)
        dismiss()
    }

    override fun downloadUpdate() {
        val taskDialog = TaskDialog(
            context,
            TaskCancellationAction(Consumer<TaskDialog> { dialog -> dialog.dismissDialog() })
        )
        taskDialog.setTitle(context.getString(R.string.update_launcher))
        Schedulers.androidUIThread().execute {
            val executor = Task.composeAsync {
                val task = FileDownloadTask(
                    NetworkUtils.toURL(version.url),
                    File(H2CO3LauncherTools.CACHE_DIR, "H2CO3Launcher.apk")
                )
                task.setName("H2CO3Launcher")
                task.whenComplete(
                    Schedulers.androidUIThread(),
                    Task.FinalizedCallback { exception ->
                        if (exception == null) {
                            val intent = Intent(Intent.ACTION_VIEW)
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            val apkUri = FileProvider.getUriForFile(
                                context,
                                context.getString(
                                    org.koishi.launcher.h2co3library.R.string.file_browser_provider
                                ),
                                File(H2CO3LauncherTools.CACHE_DIR, "H2CO3Launcher.apk")
                            )
                            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            intent.setDataAndType(apkUri, "application/vnd.android.package-archive")
                            context.startActivity(intent)
                        } else if (exception !is CancellationException) {
                            H2CO3LauncherAlertDialog.Builder(context)
                                .setCancelable(false)
                                .setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT)
                                .setMessage(
                                    context.getString(R.string.update_failed) + "\n" + exception.message
                                )
                                .setNegativeButton(
                                    context.getString(
                                        org.koishi.launcher.h2co3library.R.string.dialog_positive
                                    ),
                                    null
                                )
                                .create()
                                .show()
                        }
                    }
                )
            }.executor()
            taskDialog.setExecutor(executor)
            taskDialog.createDialog()
            executor.start()
        }
        dismiss()
    }

    override fun openNetdisk() {
        H2CO3LauncherBridge.openLink(version.netdiskUrl)
        dismiss()
    }

    override fun dismissDialog() {
        dismiss()
    }
}

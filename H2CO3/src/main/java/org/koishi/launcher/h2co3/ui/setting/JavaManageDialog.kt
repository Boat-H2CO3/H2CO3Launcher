package org.koishi.launcher.h2co3.ui.setting

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import org.koishi.launcher.h2co3.H2CO3LauncherApplication
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.settings.JavaManageController
import org.koishi.launcher.h2co3.settings.JavaManageDialogScreen
import org.koishi.launcher.h2co3.settings.JavaManageHost
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3.util.RequestCodes
import org.koishi.launcher.h2co3.util.RuntimeUtils
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.util.io.FileUtils
import org.koishi.launcher.h2co3core.util.java.JavaManager
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.browser.options.SelectionMode
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog
import org.koishi.launcher.h2co3library.component.dialog.H2CO3MaterialDialog
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Paths
import java.util.concurrent.CompletableFuture

/**
 * Compose replacement for the legacy Java management dialog.
 *
 * The version list, selection and removal confirmation live in :feature-settings;
 * file picking, archive extraction and compatibility warnings stay behind
 * [JavaManageHost].
 */
class JavaManageDialog(
    context: Context,
    private val onSelected: OnSelectedListener
) : H2CO3LauncherDialog(context), JavaManageHost {

    private lateinit var controller: JavaManageController

    init {
        setCancelable(false)
        controller = JavaManageController(
            host = this,
            onSelected = { name -> onSelected.invoke(name) },
            onDismiss = { dismiss() }
        )
        setContentView(
            ComposePage.createDialogView(this) {
                JavaManageDialogScreen(controller = controller)
            }
        )
    }

    fun createDialog() {
        show()
    }

    override fun dismiss() {
        if (::controller.isInitialized) {
            controller.dispose()
        }
        super.dismiss()
    }

    override fun importJava(
        onLoadingChanged: (Boolean) -> Unit,
        onJavaListChanged: () -> Unit
    ) {
        val builder = FileBrowser.Builder(context)
        builder.setLibMode(LibMode.FILE_CHOOSER)
        builder.setSelectionMode(SelectionMode.SINGLE_SELECTION)
        builder.create().browse(
            H2CO3LauncherApplication.getCurrentActivity(),
            RequestCodes.SELECT_JAVA_CODE
        ) { requestCode: Int, resultCode: Int, data: Intent? ->
            if (requestCode == RequestCodes.SELECT_JAVA_CODE &&
                resultCode == Activity.RESULT_OK &&
                data != null
            ) {
                val path = FileBrowser.getSelectedFiles(data)[0]
                val uri = Uri.parse(path)
                val fileName = if (AndroidUtils.isDocUri(uri)) {
                    AndroidUtils.getFileName(context, uri)
                } else {
                    File(path).name
                }
                if (!fileName.endsWith(".tar.xz")) {
                    H2CO3LauncherAlertDialog.Builder(context)
                        .setMessage(context.getString(R.string.import_java_wrong_file))
                        .setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT)
                        .setNegativeButton(null)
                        .create()
                        .show()
                    return@browse
                }
                try {
                    val inputStream = if (AndroidUtils.isDocUri(uri)) {
                        context.contentResolver.openInputStream(uri)
                    } else {
                        Files.newInputStream(Paths.get(path))
                    }
                    if (inputStream == null) return@browse
                    inputStream.use { stream ->
                        onLoadingChanged(true)
                        CompletableFuture.supplyAsync<Boolean> {
                            try {
                                val dest = File(H2CO3LauncherTools.JAVA_PATH, fileName)
                                if (dest.exists()) {
                                    FileUtils.deleteDirectory(dest)
                                }
                                RuntimeUtils.uncompressTarXZ(stream, dest)
                                RuntimeUtils.patchJava(context, dest.absolutePath)
                            } catch (e: Throwable) {
                                return@supplyAsync false
                            }
                            true
                        }.thenApplyAsync<Boolean> { success ->
                            if (success) {
                                AndroidUtils.checkElfIsAndroid(
                                    File(H2CO3LauncherTools.JAVA_PATH, fileName)
                                        .resolve("bin/java")
                                )
                            } else {
                                false
                            }
                        }.thenAcceptAsync { isAndroid ->
                            Schedulers.androidUIThread().execute {
                                onLoadingChanged(false)
                                if (isAndroid) {
                                    JavaManager.addToJavaVersion(
                                        File(H2CO3LauncherTools.JAVA_PATH, fileName)
                                    )
                                    onJavaListChanged()
                                } else {
                                    H2CO3MaterialDialog(context)
                                        .setMessage(context.getString(R.string.import_java_error))
                                        .setPositiveButton(
                                            context.getString(R.string.mod_check_continue)
                                        ) { _, _ ->
                                            JavaManager.addToJavaVersion(
                                                File(H2CO3LauncherTools.JAVA_PATH, fileName)
                                            )
                                            onJavaListChanged()
                                        }
                                        .setNegativeButton(
                                            context.getString(R.string.button_cancel)
                                        ) { _, _ ->
                                            try {
                                                FileUtils.deleteDirectory(
                                                    File(H2CO3LauncherTools.JAVA_PATH, fileName)
                                                )
                                            } catch (e: IOException) {
                                                throw RuntimeException(e)
                                            }
                                        }
                                        .create()
                                        .show()
                                }
                            }
                        }
                    }
                } catch (e: IOException) {
                    e.printStackTrace()
                }
            }
        }
    }

    interface OnSelectedListener {
        fun invoke(name: String?)
    }
}

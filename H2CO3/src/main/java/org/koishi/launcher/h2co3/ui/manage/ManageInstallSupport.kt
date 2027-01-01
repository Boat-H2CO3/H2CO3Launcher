package org.koishi.launcher.h2co3.ui.manage

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.text.Html
import android.widget.Toast
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.ModpackInstallController
import org.koishi.launcher.h2co3.download.ModpackInstallHost
import org.koishi.launcher.h2co3.download.ModpackInstallSource
import org.koishi.launcher.h2co3.download.ModpackUrlController
import org.koishi.launcher.h2co3.download.ModpackUrlScreen
import org.koishi.launcher.h2co3.download.VersionListController
import org.koishi.launcher.h2co3.download.VersionListHost
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposeAlertDialog
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.TaskDialog
import org.koishi.launcher.h2co3.ui.download.ModpackInstaller
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3.util.RequestCodes
import org.koishi.launcher.h2co3.util.TaskCancellationAction
import org.koishi.launcher.h2co3core.download.RemoteVersion
import org.koishi.launcher.h2co3core.mod.Modpack
import org.koishi.launcher.h2co3core.mod.server.ServerModpackManifest
import org.koishi.launcher.h2co3core.task.FileDownloadTask
import org.koishi.launcher.h2co3core.task.GetTask
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.task.TaskExecutor
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3core.util.gson.JsonUtils
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.browser.options.SelectionMode
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog
import java.io.File
import java.io.IOException
import java.net.URL
import java.nio.charset.Charset
import java.nio.file.Files
import java.time.Instant
import java.util.function.Consumer

class ManageModpackSelectionHandler(
    private val context: Context,
    private val activity: Activity,
    private val profile: Profile,
    private val onLocal: (File) -> Unit,
    private val onRemote: (ServerModpackManifest) -> Unit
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
                    onLocal(selectedFile)
                }
            }
        }
    }

    fun chooseRemote() {
        val dialog = ManageModpackUrlDialog(context) { urlString ->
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
                                onRemote(manifest)
                            } else {
                                Toast.makeText(context, e.message, Toast.LENGTH_SHORT).show()
                            }
                        }
                    ).executor()
                    taskDialog.setExecutor(executor)
                    taskDialog.createDialog()
                    executor.start()
                } else {
                    val modpack = Files.createTempFile("modpack", ".zip")
                    val taskDialog = createTaskDialog()
                    val executor: TaskExecutor = FileDownloadTask(url, modpack.toFile(), null)
                        .whenComplete(Schedulers.androidUIThread()) { e ->
                            if (e == null) {
                                onLocal(modpack.toFile())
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
}

private class ManageModpackUrlDialog(
    context: Context,
    private val callback: Callback
) : H2CO3LauncherDialog(context) {

    init {
        setCancelable(false)
        val controller = ModpackUrlController(
            onPositive = { callback.onPositive(it) },
            onSuccess = { dismiss() }
        )
        setContentView(
            ComposePage.createDialogView(this) {
                ModpackUrlScreen(controller = controller, onCancel = { dismiss() })
            }
        )
    }

    fun interface Callback {
        fun onPositive(urlString: String)
    }
}

private class ManageModpackInstallPageHost(
    private val context: Context,
    private val updateVersion: String?,
    private val onDismiss: () -> Unit
) : ModpackInstallHost {

    override fun showToast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    override fun showAlert(title: String, message: String, onDismiss: (() -> Unit)?) {
        ComposeAlertDialog.show(
            context = context,
            title = title,
            message = message,
            positiveText = context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive),
            cancelable = false,
            onPositive = onDismiss
        )
    }

    override fun confirmInstall(title: String, message: String, onConfirm: () -> Unit) {
        ComposeAlertDialog.show(
            context = context,
            title = title,
            message = message,
            positiveText = context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive),
            negativeText = context.getString(org.koishi.launcher.h2co3library.R.string.dialog_negative),
            onPositive = onConfirm
        )
    }

    override fun showDescription(title: String, descriptionHtml: String) {
        ComposeAlertDialog.show(
            context = context,
            title = title,
            message = Html.fromHtml(descriptionHtml, 0).toString(),
            positiveText = context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive),
            cancelable = false
        )
    }

    override fun installManuallyCreated(
        profile: Profile,
        file: File,
        name: String,
        charset: Charset,
        update: Boolean
    ) {
        val task = ModpackInstaller.getModpackInstallTask(profile, file, name, charset)
        if (task != null) {
            ModpackInstaller.installModpack(context, task, onDismiss)
        }
    }

    override fun installLocal(
        profile: Profile,
        updateVersion: String?,
        file: File,
        modpack: Modpack,
        name: String,
        update: Boolean
    ) {
        val task = if (updateVersion == null) {
            ModpackInstaller.getModpackInstallTask(context, profile, file, modpack, name)
        } else {
            ModpackInstaller.getModpackInstallTask(context, profile, updateVersion, file, modpack, name)
        }
        if (task != null) {
            ModpackInstaller.installModpack(context, task, onDismiss)
        }
    }

    override fun installRemote(
        profile: Profile,
        updateVersion: String?,
        manifest: ServerModpackManifest,
        modpack: Modpack,
        name: String,
        update: Boolean
    ) {
        val task = if (updateVersion == null) {
            ModpackInstaller.getModpackInstallTask(context, profile, manifest, modpack, name)
        } else {
            ModpackInstaller.getModpackInstallTask(
                context,
                profile,
                updateVersion,
                null,
                manifest,
                modpack,
                name
            )
        }
        if (task != null) {
            ModpackInstaller.installModpack(context, task, onDismiss)
        }
    }

    override fun dismiss() {
        onDismiss()
    }
}

fun createManageModpackInstallDeps(
    context: Context,
    profile: Profile,
    updateVersion: String?,
    source: ModpackInstallSource,
    onDismiss: () -> Unit
): ModpackInstallController {
    val host = ManageModpackInstallPageHost(context, updateVersion, onDismiss)
    return ModpackInstallController(host, profile, updateVersion, source)
}

private class ManageInstallerVersionHost(
    private val context: Context,
    private val callback: (RemoteVersion) -> Unit
) : VersionListHost {
    override fun onVersionSelected(version: RemoteVersion) {
        callback(version)
    }

    override fun formatDateTime(instant: Instant): String {
        return LocaleUtils.formatDateTime(context, instant)
    }

    override fun openWiki(release: Boolean, gameVersion: String) {
        val resId = if (release) R.string.wiki_release else R.string.wiki_snapshot
        AndroidUtils.openLink(context, context.getString(resId, gameVersion))
    }

    override fun onEmptyVersions() {
        Toast.makeText(context, context.getString(R.string.download_failed_empty), Toast.LENGTH_SHORT).show()
    }

    override fun isActive(): Boolean = true
}

fun createManageInstallerVersionController(
    context: Context,
    gameVersion: String,
    libraryId: String,
    callback: (RemoteVersion) -> Unit
): VersionListController {
    val host = ManageInstallerVersionHost(context, callback)
    return VersionListController(
        host = host,
        libraryId = libraryId,
        gameVersion = gameVersion,
        showSearch = false,
        emptyAsFailure = true,
        filterBarByType = true
    )
}

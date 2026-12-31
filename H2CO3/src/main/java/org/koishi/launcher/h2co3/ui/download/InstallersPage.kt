package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import android.content.DialogInterface
import android.view.ViewGroup
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.GameInstallerController
import org.koishi.launcher.h2co3.download.GameInstallerHost
import org.koishi.launcher.h2co3.download.GameInstallerScreen
import org.koishi.launcher.h2co3.game.H2CO3LauncherGameRepository
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.PageManager
import org.koishi.launcher.h2co3.ui.TaskDialog
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3.util.TaskCancellationAction
import org.koishi.launcher.h2co3core.download.ArtifactMalformedException
import org.koishi.launcher.h2co3core.download.DefaultDependencyManager
import org.koishi.launcher.h2co3core.download.GameBuilder
import org.koishi.launcher.h2co3core.download.LibraryAnalyzer
import org.koishi.launcher.h2co3core.download.LibraryAnalyzer.LibraryType
import org.koishi.launcher.h2co3core.download.RemoteVersion
import org.koishi.launcher.h2co3core.download.UnsupportedInstallationException
import org.koishi.launcher.h2co3core.download.VersionMismatchException
import org.koishi.launcher.h2co3core.download.game.GameAssetIndexDownloadTask
import org.koishi.launcher.h2co3core.download.game.LibraryDownloadException
import org.koishi.launcher.h2co3core.message.H2CO3MessageManager
import org.koishi.launcher.h2co3core.task.DownloadException
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.task.TaskExecutor
import org.koishi.launcher.h2co3core.task.TaskListener
import org.koishi.launcher.h2co3core.util.StringUtils
import org.koishi.launcher.h2co3core.util.function.ExceptionalRunnable
import org.koishi.launcher.h2co3core.util.io.ResponseCodeException
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools
import org.koishi.launcher.h2co3library.component.dialog.H2CO3MaterialDialog
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.File
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.CancellationException
import java.util.function.Consumer
import java.util.zip.ZipException

private class InstallersPageHost(
    private val context: Context,
    private val parent: H2CO3LauncherUILayout,
    private val gameVersion: String
) : GameInstallerHost {
    var taskListPaneAlert: androidx.appcompat.app.AlertDialog? = null

    override fun chooseVersion(libraryId: String, onSelected: (RemoteVersion) -> Unit) {
        if (LibraryType.FABRIC_API.patchId == libraryId) {
            MaterialAlertDialogBuilder(context)
                .setCancelable(false)
                .setMessage(context.getString(R.string.install_installer_fabric_api_warning))
                .setNegativeButton(
                    context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive),
                    DialogInterface.OnClickListener { _, _ -> }
                )
                .show()
        }
        val page = InstallerVersionPage(
            context,
            PageManager.PAGE_ID_TEMP,
            parent,
            gameVersion,
            libraryId,
            InstallerVersionPage.Callback { remoteVersion ->
                onSelected(remoteVersion)
                DownloadPageManager.instance?.dismissCurrentTempPage()
            }
        )
        DownloadPageManager.instance?.showTempPage(page)
    }

    override fun install(gameVersion: String, name: String, libraries: Map<String, RemoteVersion>) {
        val profile = Profiles.getSelectedProfile()
        if (name.isBlank()) {
            Toast.makeText(context, context.getString(R.string.input_not_empty), Toast.LENGTH_SHORT).show()
        } else if (profile.repository.versionIdConflicts(name)) {
            Toast.makeText(context, context.getString(R.string.install_new_game_already_exists), Toast.LENGTH_SHORT).show()
        } else if (!H2CO3LauncherGameRepository.isValidVersionId(name)) {
            Toast.makeText(context, context.getString(R.string.install_new_game_malformed), Toast.LENGTH_SHORT).show()
        } else {
            val builder: GameBuilder = profile.dependency.gameBuilder()
            builder.name(name)
            builder.gameVersion(gameVersion)
            for ((libraryId, remoteVersion) in libraries) {
                if (libraryId != LibraryAnalyzer.LibraryType.MINECRAFT.patchId) {
                    builder.version(remoteVersion)
                }
            }

            val task = builder.buildAsync()
                .whenComplete { _ ->
                    Profiles.getSelectedProfile().repository.refreshVersions()
                }
                .thenRunAsync(Schedulers.androidUIThread(), ExceptionalRunnable<Exception> {
                    val selectedProfile = Profiles.getSelectedProfile()
                    selectedProfile.selectedVersion = name
                    if (libraries.isNotEmpty()) {
                        if (libraries.containsKey(LibraryType.OPTIFINE.patchId) && libraries.size == 1) {
                            return@ExceptionalRunnable
                        }
                        File(selectedProfile.repository.getRunDirectory(selectedProfile.selectedVersion), "mods").mkdirs()
                    }
                })

            val taskListPane = TaskDialog(
                context,
                TaskCancellationAction(Consumer<TaskDialog> { it.dismissDialog() })
            )
            val alert = taskListPane.create()
            taskListPaneAlert = alert
            taskListPane.setCancel(TaskCancellationAction(Runnable { alert.dismiss() }))
            alert.window?.setLayout(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            alert.show()

            Schedulers.androidUIThread().execute {
                val executor = task.executor(object : TaskListener() {
                    override fun onStop(success: Boolean, taskExecutor: TaskExecutor) {
                        Schedulers.androidUIThread().execute {
                            alert.dismiss()
                            if (success) {
                                H2CO3LauncherTools.showMessage(
                                    H2CO3MessageManager.NotificationItem.Type.INFO,
                                    context.getString(R.string.install_success)
                                )
                            } else if (taskExecutor.exception != null) {
                                H2CO3LauncherTools.showMessage(
                                    H2CO3MessageManager.NotificationItem.Type.ERROR,
                                    taskExecutor.exception.toString()
                                )
                            }
                        }
                    }
                })
                taskListPane.setExecutor(executor, true)
                alert.show()
                executor.start()
            }
        }
    }
}

private class InstallersPageDeps(
    val controller: GameInstallerController,
    val host: InstallersPageHost
)

private fun createInstallersPageDeps(
    context: Context,
    parent: H2CO3LauncherUILayout,
    gameVersion: String
): InstallersPageDeps {
    val host = InstallersPageHost(context, parent, gameVersion)
    val controller = GameInstallerController(host, gameVersion)
    return InstallersPageDeps(controller, host)
}

/**
 * Compose replacement for the legacy new-game installer page: instance name
 * input, loader/library compatibility rows, version chooser bridge and game
 * build task dispatch.
 */
class InstallersPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: InstallersPageDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        GameInstallerScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        gameVersion: String
    ) : this(context, id, parent, createInstallersPageDeps(context, parent, gameVersion))

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }

    companion object {
        @JvmStatic
        fun alertFailureMessage(context: Context, exception: Exception, next: Runnable) {
            val builder = H2CO3MaterialDialog(context)
            builder.setCancelable(false)
            builder.setNegativeButton(
                context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive),
                DialogInterface.OnClickListener { _, _ -> next.run() }
            )
            var title = ""
            var msg = ""
            val cause = exception.cause
            when {
                exception is LibraryDownloadException -> {
                    var message = AndroidUtils.getLocalizedText(
                        context,
                        "launch_failed_download_library",
                        exception.library.name
                    ) + "\n"
                    if (cause is ResponseCodeException) {
                        val responseCode = cause.responseCode
                        val url: URL = cause.url
                        message += if (responseCode == 404) {
                            AndroidUtils.getLocalizedText(context, "download_code_404", url)
                        } else {
                            AndroidUtils.getLocalizedText(context, "download_failed", url, responseCode)
                        }
                    } else {
                        message += StringUtils.getStackTrace(cause)
                    }
                    title = context.getString(R.string.install_failed_downloading)
                    msg = message
                }

                exception is DownloadException -> {
                    val url: URL = exception.url
                    if (cause is SocketTimeoutException) {
                        title = context.getString(R.string.install_failed_downloading)
                        msg = AndroidUtils.getLocalizedText(
                            context,
                            "install_failed_downloading_timeout",
                            url
                        )
                    } else if (cause is ResponseCodeException) {
                        if (AndroidUtils.hasStringId(context, "download_code_" + cause.responseCode)) {
                            title = context.getString(R.string.install_failed_downloading)
                            msg = AndroidUtils.getLocalizedText(
                                context,
                                "download_code_" + cause.responseCode,
                                url
                            )
                        } else {
                            title = context.getString(R.string.install_failed_downloading)
                            msg = AndroidUtils.getLocalizedText(
                                context,
                                "install_failed_downloading_detail",
                                url
                            )
                        }
                    } else {
                        title = context.getString(R.string.install_failed_downloading)
                        msg = AndroidUtils.getLocalizedText(
                            context,
                            "install_failed_downloading_detail",
                            url
                        ) + "\n" + StringUtils.getStackTrace(cause)
                    }
                }

                exception is UnsupportedInstallationException -> {
                    if (exception.reason == UnsupportedInstallationException.FORGE_1_17_OPTIFINE_H1_PRE2) {
                        title = context.getString(R.string.install_failed)
                        msg = context.getString(R.string.install_failed_optifine_forge_1_17)
                    } else {
                        title = context.getString(R.string.install_failed)
                        msg = context.getString(R.string.install_failed_optifine_conflict)
                    }
                }

                exception is DefaultDependencyManager.UnsupportedLibraryInstallerException -> {
                    title = context.getString(R.string.install_failed)
                    msg = context.getString(R.string.install_failed_install_online)
                }

                exception is ArtifactMalformedException || exception is ZipException -> {
                    title = context.getString(R.string.install_failed)
                    msg = context.getString(R.string.install_failed_malformed)
                }

                exception is GameAssetIndexDownloadTask.GameAssetIndexMalformedException -> {
                    title = context.getString(R.string.install_failed)
                    msg = context.getString(R.string.assets_index_malformed)
                }

                exception is VersionMismatchException -> {
                    title = context.getString(R.string.install_failed)
                    msg = AndroidUtils.getLocalizedText(
                        context,
                        "install_failed_version_mismatch",
                        exception.expect,
                        exception.actual
                    )
                }

                exception is CancellationException -> {
                    title = ""
                    msg = ""
                }

                else -> {
                    title = context.getString(R.string.install_failed)
                    msg = StringUtils.getStackTrace(exception)
                }
            }
            builder.setTitle(title)
            builder.setMessage(msg)
            if (exception !is CancellationException) {
                builder.create().show()
            }
        }
    }
}

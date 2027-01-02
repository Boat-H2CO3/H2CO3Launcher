package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import android.view.ViewGroup
import android.widget.Toast
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.GameInstallerController
import org.koishi.launcher.h2co3.download.GameInstallerHost
import org.koishi.launcher.h2co3.download.GameInstallerScreen
import org.koishi.launcher.h2co3.game.H2CO3LauncherGameRepository
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.ui.ComposeAlertDialog
import org.koishi.launcher.h2co3.ui.TaskDialog
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3.util.TaskCancellationAction
import org.koishi.launcher.h2co3core.download.ArtifactMalformedException
import org.koishi.launcher.h2co3core.download.ComponentRemoteVersion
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
import java.io.File
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.CancellationException
import java.util.function.Consumer
import java.util.zip.ZipException

private class InstallersPageHost(
    private val context: Context,
    private val openVersionChooser: (String, String, (RemoteVersion) -> Unit) -> Unit,
    private val gameVersion: String
) : GameInstallerHost {

    override fun chooseVersion(libraryId: String, onSelected: (RemoteVersion) -> Unit) {
        if (LibraryType.FABRIC_API.patchId == libraryId) {
            ComposeAlertDialog.show(
                context = context,
                title = null,
                message = context.getString(R.string.install_installer_fabric_api_warning),
                positiveText = context.getString(
                    org.koishi.launcher.h2co3.R.string.dialog_positive
                ),
                cancelable = false
            )
        }
        openVersionChooser(gameVersion, libraryId, onSelected)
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
                    if (remoteVersion is ComponentRemoteVersion) {
                        builder.version(remoteVersion)
                    } else {
                        builder.version(libraryId, remoteVersion.getSelfVersion())
                    }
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
            taskListPane.setCancel(TaskCancellationAction(Runnable { taskListPane.dismiss() }))
            taskListPane.window?.setLayout(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            taskListPane.show()

            Schedulers.androidUIThread().execute {
                val executor = task.executor(object : TaskListener() {
                    override fun onStop(success: Boolean, taskExecutor: TaskExecutor) {
                        Schedulers.androidUIThread().execute {
                            taskListPane.dismiss()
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
                executor.start()
            }
        }
    }
}

internal fun createInstallersController(
    context: Context,
    gameVersion: String,
    openVersionChooser: (String, String, (RemoteVersion) -> Unit) -> Unit
): GameInstallerController {
    val host = InstallersPageHost(context, openVersionChooser, gameVersion)
    return GameInstallerController(host, gameVersion)
}

/**
 * Shared failure dialog helper for game / library installer tasks.
 */
object InstallersPage {
    @JvmStatic
    fun alertFailureMessage(context: Context, exception: Exception, next: Runnable) {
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
            if (exception !is CancellationException) {
                ComposeAlertDialog.show(
                    context = context,
                    title = title,
                    message = msg,
                    positiveText = context.getString(
                        org.koishi.launcher.h2co3.R.string.dialog_positive
                    ),
                    cancelable = false,
                    onPositive = { next.run() }
                )
            }
    }
}
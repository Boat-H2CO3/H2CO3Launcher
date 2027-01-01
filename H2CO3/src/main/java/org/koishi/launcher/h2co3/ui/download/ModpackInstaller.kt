package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.game.ManuallyCreatedModpackException
import org.koishi.launcher.h2co3.game.ModpackHelper
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposeAlertDialog
import org.koishi.launcher.h2co3.ui.TaskDialog
import org.koishi.launcher.h2co3.ui.manage.ManagePageManager
import org.koishi.launcher.h2co3.util.TaskCancellationAction
import org.koishi.launcher.h2co3core.mod.MismatchedModpackTypeException
import org.koishi.launcher.h2co3core.mod.Modpack
import org.koishi.launcher.h2co3core.mod.ModpackCompletionException
import org.koishi.launcher.h2co3core.mod.UnsupportedModpackException
import org.koishi.launcher.h2co3core.mod.server.ServerModpackManifest
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.task.TaskExecutor
import org.koishi.launcher.h2co3core.task.TaskListener
import org.koishi.launcher.h2co3core.util.function.ExceptionalRunnable
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.charset.Charset
import java.util.function.Consumer

object ModpackInstaller {

    @JvmStatic
    fun installModpack(context: Context, task: Task<*>?, update: Boolean) {
        val pane = TaskDialog(
            context,
            TaskCancellationAction(Consumer<TaskDialog> { it.dismissDialog() })
        )
        pane.setTitle(context.getString(R.string.install_modpack))
        Schedulers.androidUIThread().execute {
            val executor = task?.executor(object : TaskListener() {
                override fun onStop(success: Boolean, taskExecutor: TaskExecutor) {
                    Schedulers.androidUIThread().execute {
                        if (success) {
                            showAlert(
                                context,
                                H2CO3LauncherAlertDialog.AlertLevel.INFO,
                                null,
                                context.getString(R.string.install_success)
                            ) {
                                dismissHost(update)
                            }
                        } else {
                            val exception = taskExecutor.exception ?: return@execute
                            if (exception is ModpackCompletionException) {
                                if (exception.cause is FileNotFoundException) {
                                    showAlert(
                                        context,
                                        H2CO3LauncherAlertDialog.AlertLevel.ALERT,
                                        context.getString(R.string.install_failed),
                                        context.getString(R.string.modpack_type_curse_not_found)
                                    ) {
                                        dismissHost(update)
                                    }
                                } else {
                                    showAlert(
                                        context,
                                        H2CO3LauncherAlertDialog.AlertLevel.INFO,
                                        null,
                                        context.getString(R.string.install_success)
                                    ) {
                                        dismissHost(update)
                                    }
                                }
                            } else {
                                InstallersPage.alertFailureMessage(context, exception, Runnable {})
                            }
                        }
                    }
                }
            })
            if (executor != null) {
                pane.setExecutor(executor)
                pane.createDialog()
                executor.start()
            }
        }
    }

    @JvmStatic
    fun getModpackInstallTask(
        profile: Profile,
        selected: File,
        name: String,
        charset: Charset
    ): Task<*>? {
        return getModpackInstallTaskAsync(
            null, profile, null, selected, null, null, name, charset, true
        )
    }

    @JvmStatic
    fun getModpackInstallTask(
        context: Context?,
        profile: Profile,
        serverModpackManifest: ServerModpackManifest,
        modpack: Modpack,
        name: String
    ): Task<*>? {
        return getModpackInstallTask(context, profile, null, null, serverModpackManifest, modpack, name)
    }

    @JvmStatic
    fun getModpackInstallTask(
        context: Context?,
        profile: Profile,
        selected: File,
        modpack: Modpack,
        name: String
    ): Task<*>? {
        return getModpackInstallTask(context, profile, null, selected, null, modpack, name)
    }

    @JvmStatic
    fun getModpackInstallTask(
        context: Context?,
        profile: Profile,
        updateVersion: String?,
        selected: File?,
        modpack: Modpack,
        name: String
    ): Task<*>? {
        return getModpackInstallTask(
            context, profile, updateVersion, selected, null, modpack, name
        )
    }

    @JvmStatic
    fun getModpackInstallTask(
        context: Context?,
        profile: Profile,
        updateVersion: String?,
        selected: File?,
        serverModpackManifest: ServerModpackManifest?,
        modpack: Modpack,
        name: String
    ): Task<*>? {
        return getModpackInstallTaskAsync(
            context, profile, updateVersion, selected, serverModpackManifest, modpack, name, null, false
        )
    }

    private fun getModpackInstallTaskAsync(
        context: Context?,
        profile: Profile,
        updateVersion: String?,
        selected: File?,
        serverModpackManifest: ServerModpackManifest?,
        modpack: Modpack?,
        name: String?,
        charset: Charset?,
        isManuallyCreated: Boolean
    ): Task<*>? {
        if (isManuallyCreated) {
            return ModpackHelper.getInstallManuallyCreatedModpackTask(
                profile,
                selected!!,
                name!!,
                charset!!
            )
        }

        if ((selected == null && serverModpackManifest == null) || modpack == null || name == null) {
            return null
        }

        if (updateVersion != null) {
            if (selected == null) {
                showAlert(
                    context,
                    H2CO3LauncherAlertDialog.AlertLevel.ALERT,
                    context?.getString(R.string.message_error),
                    context?.getString(R.string.modpack_unsupported).orEmpty()
                )
                return null
            }
            try {
                return if (serverModpackManifest != null) {
                    ModpackHelper.getUpdateTask(
                        profile,
                        serverModpackManifest,
                        modpack.encoding,
                        name,
                        ModpackHelper.readModpackConfiguration(
                            profile.repository.getModpackConfiguration(name)
                        )
                    )
                } else {
                    ModpackHelper.getUpdateTask(
                        profile,
                        selected,
                        modpack.encoding,
                        name,
                        ModpackHelper.readModpackConfiguration(
                            profile.repository.getModpackConfiguration(name)
                        )
                    )
                }
            } catch (e: UnsupportedModpackException) {
                showAlert(
                    context,
                    H2CO3LauncherAlertDialog.AlertLevel.ALERT,
                    context?.getString(R.string.message_error),
                    context?.getString(R.string.modpack_unsupported).orEmpty()
                )
            } catch (e: ManuallyCreatedModpackException) {
                showAlert(
                    context,
                    H2CO3LauncherAlertDialog.AlertLevel.ALERT,
                    context?.getString(R.string.message_error),
                    context?.getString(R.string.modpack_unsupported).orEmpty()
                )
            } catch (e: MismatchedModpackTypeException) {
                showAlert(
                    context,
                    H2CO3LauncherAlertDialog.AlertLevel.ALERT,
                    context?.getString(R.string.message_error),
                    context?.getString(R.string.modpack_mismatched_type).orEmpty()
                )
            } catch (e: IOException) {
                showAlert(
                    context,
                    H2CO3LauncherAlertDialog.AlertLevel.ALERT,
                    context?.getString(R.string.message_error),
                    context?.getString(R.string.modpack_invalid).orEmpty()
                )
            }
            return null
        } else {
            return if (serverModpackManifest != null) {
                ModpackHelper.getInstallTask(profile, serverModpackManifest, name, modpack)
                    .thenRunAsync(
                        Schedulers.androidUIThread(),
                        ExceptionalRunnable<Exception> { profile.selectedVersion = name }
                    )
            } else {
                ModpackHelper.getInstallTask(profile, selected!!, name, modpack)
                    .thenRunAsync(
                        Schedulers.androidUIThread(),
                        ExceptionalRunnable<Exception> { profile.selectedVersion = name }
                    )
            }
        }
    }

    private fun showAlert(
        context: Context?,
        level: H2CO3LauncherAlertDialog.AlertLevel,
        title: String?,
        message: String,
        onPositive: (() -> Unit)? = null
    ) {
        if (context == null) return
        val titleText = title ?: context.getString(
            if (level == H2CO3LauncherAlertDialog.AlertLevel.INFO) {
                org.koishi.launcher.h2co3library.R.string.dialog_info
            } else {
                org.koishi.launcher.h2co3library.R.string.dialog_alert
            }
        )
        ComposeAlertDialog.show(
            context = context,
            title = titleText,
            message = message,
            positiveText = context.getString(
                org.koishi.launcher.h2co3library.R.string.dialog_positive
            ),
            cancelable = false,
            onPositive = onPositive
        )
    }

    private fun dismissHost(update: Boolean) {
        if (update) {
            ManagePageManager.instance?.dismissCurrentTempPage()
        } else {
            DownloadPageManager.instance?.dismissCurrentTempPage()
        }
    }
}

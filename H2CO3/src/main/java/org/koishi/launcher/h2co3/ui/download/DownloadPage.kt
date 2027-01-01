package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import android.widget.Toast
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.DownloadKind
import org.koishi.launcher.h2co3.download.DownloadSearchController
import org.koishi.launcher.h2co3.download.DownloadSearchHost
import org.koishi.launcher.h2co3.setting.DownloadProviders
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposeAlertDialog
import org.koishi.launcher.h2co3.ui.TaskDialog
import org.koishi.launcher.h2co3.ui.version.Versions
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3.util.TaskCancellationAction
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.task.FileDownloadTask
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3core.util.io.NetworkUtils
import java.nio.file.Path
import java.util.concurrent.CancellationException
import java.util.function.Consumer

internal fun downloadCallbackFor(
    context: Context,
    kind: DownloadKind
): RemoteModDownloadCallback? = when (kind) {
    DownloadKind.MODPACK -> RemoteModDownloadCallback { profile, _, file ->
        Versions.downloadModpackImpl(context, profile, file)
    }
    DownloadKind.MOD -> RemoteModDownloadCallback { profile, version, file ->
        DownloadPage.downloadAddon(context, profile, version, file, "mods")
    }
    DownloadKind.RESOURCE_PACK -> RemoteModDownloadCallback { profile, version, file ->
        DownloadPage.downloadAddon(context, profile, version, file, "resourcepacks")
    }
    DownloadKind.SHADER_PACK -> RemoteModDownloadCallback { profile, version, file ->
        DownloadPage.downloadAddon(context, profile, version, file, "shaderpacks")
    }
    DownloadKind.WORLD -> null
}

private class DownloadPageHost(
    private val context: Context,
    private val controllerProvider: () -> DownloadSearchController,
    private val openAddon: (RemoteMod) -> Unit,
    private val installModpack: () -> Unit
) : DownloadSearchHost {

    override val isChinese: Boolean
        get() = LocaleUtils.isChinese(context)

    override fun localizeCategory(categoryId: String, modrinth: Boolean): String {
        return if (modrinth) {
            AndroidUtils.getLocalizedText(context, "modrinth_category_" + categoryId.replace("-", "_"))
        } else {
            AndroidUtils.getLocalizedText(context, "curse_category_" + categoryId)
        }
    }

    override fun openAddon(mod: RemoteMod) {
        openAddon(mod)
    }

    override fun installModpack() {
        installModpack()
    }
}

internal fun createDownloadSearchController(
    context: Context,
    kind: DownloadKind,
    openAddon: (RemoteMod) -> Unit,
    installModpack: () -> Unit
): DownloadSearchController {
    lateinit var controller: DownloadSearchController
    val host = DownloadPageHost(
        context = context,
        controllerProvider = { controller },
        openAddon = openAddon,
        installModpack = installModpack
    )
    controller = DownloadSearchController(host, kind)
    return controller
}

object DownloadPage {

    @JvmStatic
    fun downloadAddon(
        context: Context,
        profile: Profile,
        version: String?,
        file: RemoteMod.Version,
        subdirectoryName: String
    ) {
        val resolvedVersion = version ?: profile.selectedVersion
        val runDirectory: Path = if (profile.repository.hasVersion(resolvedVersion)) {
            profile.repository.getRunDirectory(resolvedVersion).toPath()
        } else {
            profile.repository.baseDirectory.toPath()
        }

        val dialog = DownloadAddonDialog(context, file.file.filename) { name ->
            val dest = runDirectory.resolve(subdirectoryName).resolve(name)
            val taskListPane = TaskDialog(
                context,
                TaskCancellationAction(Consumer<TaskDialog> { dialog -> dialog.dismissDialog() })
            )
            Schedulers.androidUIThread().execute {
                val executor = Task.composeAsync {
                    val task = FileDownloadTask(
                        NetworkUtils.toURL(file.file.url),
                        dest.toFile()
                    )
                    task.setName(file.name)
                    task
                }.whenComplete(Schedulers.androidUIThread()) { exception ->
                    if (exception != null) {
                        if (exception is CancellationException) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.message_cancelled),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            ComposeAlertDialog.show(
                                context = context,
                                title = context.getString(R.string.install_failed_downloading),
                                message = DownloadProviders.localizeErrorMessage(context, exception),
                                positiveText = context.getString(
                                    org.koishi.launcher.h2co3library.R.string.dialog_positive
                                ),
                                cancelable = false
                            )
                        }
                    } else {
                        Toast.makeText(
                            context,
                            context.getString(R.string.install_success),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }.executor()
                taskListPane.setExecutor(executor)
                taskListPane.createDialog()
                executor.start()
            }
        }
        dialog.show()
    }
}

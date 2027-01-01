package org.koishi.launcher.h2co3.ui.download

import android.app.Activity
import android.content.Context
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.RemoteModVersionController
import org.koishi.launcher.h2co3.download.RemoteModVersionHost
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.TaskDialog
import org.koishi.launcher.h2co3.util.RequestCodes
import org.koishi.launcher.h2co3.util.TaskCancellationAction
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.task.FileDownloadTask
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.io.NetworkUtils
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.browser.options.SelectionMode
import java.io.File
import java.util.function.Consumer

fun interface RemoteModDownloadCallback {
    fun download(profile: Profile, version: String?, file: RemoteMod.Version)
}

internal class RemoteModVersionSession(
    private val context: Context,
    private val profileVersion: Profile.ProfileVersion?,
    private val callback: RemoteModDownloadCallback?,
    versions: List<RemoteMod.Version>,
    private val showDetails: Boolean,
    private val openDetails: (RemoteModVersionSession, RemoteMod.Version) -> Unit
) : RemoteModVersionHost {

    val controller: RemoteModVersionController = RemoteModVersionController(this, versions)

    override fun selectVersion(modVersion: RemoteMod.Version) {
        if (showDetails) {
            openDetails(this, modVersion)
        } else {
            download(modVersion)
        }
    }

    fun download(file: RemoteMod.Version) {
        val current = profileVersion
        if (callback == null || current == null) {
            saveAs(file)
        } else {
            callback.download(current.profile, current.version, file)
        }
    }

    fun saveAs(file: RemoteMod.Version) {
        val builder = FileBrowser.Builder(context)
        builder.setLibMode(LibMode.FOLDER_CHOOSER)
        builder.setSelectionMode(SelectionMode.SINGLE_SELECTION)
        builder.create().browse(activityContext(), RequestCodes.SELECT_DOWNLOAD_FOLDER_CODE) { requestCode, resultCode, data ->
            if (requestCode == RequestCodes.SELECT_DOWNLOAD_FOLDER_CODE &&
                resultCode == Activity.RESULT_OK &&
                data != null
            ) {
                val folder = FileBrowser.getSelectedFiles(data)[0] ?: return@browse
                val dialog = TaskDialog(
                    context,
                    TaskCancellationAction(Consumer<TaskDialog> { d -> d.dismissDialog() })
                )
                dialog.setTitle(context.getString(R.string.message_downloading))
                Schedulers.androidUIThread().execute {
                    val executor = Task.composeAsync {
                        val task = FileDownloadTask(
                            NetworkUtils.toURL(file.file.url),
                            File(folder, file.file.filename),
                            file.file.integrityCheck
                        )
                        task.setName(file.name)
                        task
                    }.executor()
                    dialog.setExecutor(executor)
                    dialog.createDialog()
                    executor.start()
                }
            }
        }
    }

    private fun activityContext(): Activity = context as Activity
}

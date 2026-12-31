package org.koishi.launcher.h2co3.ui.download

import android.app.Activity
import android.content.Context
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.RemoteModVersionController
import org.koishi.launcher.h2co3.download.RemoteModVersionHost
import org.koishi.launcher.h2co3.download.RemoteModVersionScreen
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.PageManager
import org.koishi.launcher.h2co3.ui.TaskDialog
import org.koishi.launcher.h2co3.util.RequestCodes
import org.koishi.launcher.h2co3.util.TaskCancellationAction
import org.koishi.launcher.h2co3core.mod.ModLoaderType
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.task.FileDownloadTask
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.io.NetworkUtils
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.browser.options.SelectionMode
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherTempPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.File
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.function.Consumer

private class RemoteModVersionDeps(
    val controller: RemoteModVersionController,
    val host: RemoteModVersionPageHost
)

private class RemoteModVersionPageHost(
    private val context: Context,
    private val parent: H2CO3LauncherUILayout,
    private val version: Profile.ProfileVersion?,
    private val callback: RemoteModVersionPage.DownloadCallback?,
    private val downloadPage: DownloadPage
) : RemoteModVersionHost {
    var page: RemoteModVersionPage? = null

    override fun selectVersion(modVersion: RemoteMod.Version) {
        if (downloadPage.id == DownloadPageManager.PAGE_ID_DOWNLOAD_MOD) {
            val lastPage = page ?: return
            val detailsPage = RemoteModDownloadPage(
                context,
                PageManager.PAGE_ID_TEMP,
                parent,
                R.layout.page_download_addon,
                version,
                modVersion,
                callback,
                lastPage,
                downloadPage
            )
            DownloadPageManager.instance?.showTempPage(detailsPage)
        } else {
            download(modVersion)
        }
    }

    fun download(file: RemoteMod.Version) {
        val current = version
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

    private fun activityContext(): Activity {
        val current = page
        return if (current != null) current.activity else context as Activity
    }
}

private fun createRemoteModVersionDeps(
    context: Context,
    parent: H2CO3LauncherUILayout,
    versions: List<RemoteMod.Version>,
    version: Profile.ProfileVersion?,
    callback: RemoteModVersionPage.DownloadCallback?,
    downloadPage: DownloadPage
): RemoteModVersionDeps {
    val host = RemoteModVersionPageHost(context, parent, version, callback, downloadPage)
    val controller = RemoteModVersionController(host, versions)
    return RemoteModVersionDeps(controller, host)
}

/**
 * Compose replacement for the legacy remote add-on version list page.
 */
class RemoteModVersionPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: RemoteModVersionDeps
) : H2CO3LauncherTempPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        RemoteModVersionScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout,
        versions: List<RemoteMod.Version>,
        version: Profile.ProfileVersion?,
        callback: DownloadCallback?,
        downloadPage: DownloadPage
    ) : this(
        context,
        id,
        parent,
        createRemoteModVersionDeps(context, parent, versions, version, callback, downloadPage)
    )

    init {
        deps.host.page = this
    }

    fun download(file: RemoteMod.Version) {
        deps.host.download(file)
    }

    fun saveAs(file: RemoteMod.Version) {
        deps.host.saveAs(file)
    }

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onRestart() {
    }

    fun interface DownloadCallback {
        fun download(profile: Profile, version: String?, file: RemoteMod.Version)
    }

    companion object {
        @JvmField
        val FORMATTER: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.FULL)
            .withLocale(Locale.getDefault())
            .withZone(ZoneId.systemDefault())

        @JvmStatic
        fun getTag(context: Context, version: RemoteMod.Version): String {
            val builder = StringBuilder()
            when (version.versionType) {
                RemoteMod.VersionType.Beta, RemoteMod.VersionType.Alpha ->
                    builder.append(context.getString(R.string.version_game_snapshot))
                else ->
                    builder.append(context.getString(R.string.version_game_release))
            }
            for (loader in version.loaders) {
                when (loader) {
                    ModLoaderType.FORGE -> builder.append("   ")
                        .append(context.getString(R.string.install_installer_forge))
                    ModLoaderType.NEO_FORGED -> builder.append("   ")
                        .append(context.getString(R.string.install_installer_neoforge))
                    ModLoaderType.FABRIC -> builder.append("   ")
                        .append(context.getString(R.string.install_installer_fabric))
                    ModLoaderType.LITE_LOADER -> builder.append("   ")
                        .append(context.getString(R.string.install_installer_liteloader))
                    ModLoaderType.QUILT -> builder.append("   ")
                        .append(context.getString(R.string.install_installer_quilt))
                    else -> {
                    }
                }
            }
            return builder.toString()
        }
    }
}

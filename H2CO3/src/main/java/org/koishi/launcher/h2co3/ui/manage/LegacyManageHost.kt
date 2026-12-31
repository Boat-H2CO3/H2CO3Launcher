package org.koishi.launcher.h2co3.ui.manage

import android.app.Activity
import android.net.Uri
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.feature.manage.R as FeatureManageR
import org.koishi.launcher.h2co3.manage.ManageHost
import org.koishi.launcher.h2co3.ui.PageManager
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3.util.RequestCodes
import org.koishi.launcher.h2co3core.game.World
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.util.FutureCallback
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3core.util.versioning.VersionNumber
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools
import org.koishi.launcher.h2co3library.R as UiKitR
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.browser.options.SelectionMode
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.InvalidPathException
import java.nio.file.Path
import java.util.ArrayList
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.logging.Level

/**
 * App-side [ManageHost] for the Compose manage pages. World actions open the
 * Compose info page and export dialog, or the datapack temp page, and keep the
 * existing world import / naming dialogs.
 */
class LegacyManageHost(
    private val activity: BaseActivity,
    private val parent: H2CO3LauncherUILayout
) : ManageHost {

    override fun addWorld(savesDir: Path, onInstalled: () -> Unit) {
        val builder = FileBrowser.Builder(activity)
        builder.setLibMode(LibMode.FILE_CHOOSER)
        builder.setSelectionMode(SelectionMode.SINGLE_SELECTION)
        val suffix = ArrayList<String>()
        suffix.add(".zip")
        builder.setSuffix(suffix)
        builder.create().browse(activity, RequestCodes.SELECT_WORLD_CODE) { requestCode, resultCode, data ->
            if (requestCode == RequestCodes.SELECT_WORLD_CODE && resultCode == Activity.RESULT_OK && data != null) {
                val selected = FileBrowser.getSelectedFiles(data)
                if (selected.isNullOrEmpty()) return@browse
                var path = selected[0]
                val uri = Uri.parse(path)
                if (AndroidUtils.isDocUri(uri)) {
                    path = AndroidUtils.copyFileToDir(activity, uri, File(H2CO3LauncherTools.CACHE_DIR))
                }
                installWorld(File(path), savesDir, onInstalled)
            }
        }
    }

    override fun showWorldInfo(world: World) {
        try {
            val page = WorldInfoPage(activity, PageManager.PAGE_ID_TEMP, parent, world)
            ManagePageManager.instance?.showTempPage(page)
        } catch (e: Exception) {
            // Preserve the legacy behavior of ignoring info-page construction failures.
        }
    }

    override fun manageDatapacks(world: World) {
        val gameVersion = world.gameVersion
        if (gameVersion == null || // old game will not write game version to level.dat
            (VersionNumber.isIntVersionNumber(gameVersion) // we don't parse snapshot version
                && VersionNumber.asVersion(gameVersion)
                    .compareTo(VersionNumber.asVersion("1.13")) < 0)
        ) {
            val builder = H2CO3LauncherAlertDialog.Builder(activity)
            builder.setCancelable(false)
            builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO)
            builder.setMessage(activity.getString(R.string.world_datapack_1_13))
            builder.setNegativeButton(activity.getString(UiKitR.string.dialog_positive), null)
            builder.create().show()
            return
        }
        val page = DatapackListPage(activity, PageManager.PAGE_ID_TEMP, parent, world.file)
        ManagePageManager.instance?.showTempPage(page)
    }

    override fun exportWorld(world: World) {
        val builder = FileBrowser.Builder(activity)
        builder.setLibMode(LibMode.FOLDER_CHOOSER)
        builder.setSelectionMode(SelectionMode.SINGLE_SELECTION)
        builder.create().browse(activity, RequestCodes.SELECT_WORLD_EXPORT_CODE) { requestCode, resultCode, data ->
            if (requestCode == RequestCodes.SELECT_WORLD_EXPORT_CODE && resultCode == Activity.RESULT_OK && data != null) {
                val path = FileBrowser.getSelectedFiles(data)[0]
                WorldExportDialog(activity, world, path).show()
            }
        }
    }

    private fun installWorld(zipFile: File, savesDir: Path, onInstalled: () -> Unit) {
        val builder = H2CO3LauncherAlertDialog.Builder(activity)
        builder.setCancelable(false)
        builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO)
        builder.setMessage(activity.getString(FeatureManageR.string.world_add))
        val installDialog = builder.create()
        installDialog.show()

        CompletableFuture.supplyAsync<World> {
            try {
                World(zipFile.toPath())
            } catch (e: Exception) {
                throw CompletionException(e)
            }
        }.whenCompleteAsync({ world, error ->
            installDialog.dismiss()
            if (error != null) {
                val cause = (error as? CompletionException)?.cause ?: error
                Logging.LOG.log(Level.WARNING, "Unable to parse world file $zipFile", cause)
                val alert = H2CO3LauncherAlertDialog.Builder(activity)
                alert.setCancelable(false)
                alert.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT)
                alert.setMessage(activity.getString(R.string.world_import_invalid))
                alert.setNegativeButton(activity.getString(UiKitR.string.dialog_positive), null)
                alert.create().show()
            } else if (world != null) {
                WorldNameDialog(
                    activity,
                    world.getWorldName(),
                    FutureCallback<String> { name, resolve, reject ->
                        CompletableFuture.runAsync {
                            try {
                                world.install(savesDir, name)
                            } catch (e: Exception) {
                                throw CompletionException(e)
                            }
                        }.whenCompleteAsync({ _, installError ->
                            if (installError == null) {
                                onInstalled()
                                resolve.run()
                            } else {
                                val e = (installError as? CompletionException)?.cause ?: installError
                                when {
                                    e is FileAlreadyExistsException -> reject.accept(
                                        AndroidUtils.getLocalizedText(
                                            activity,
                                            "world_import_failed",
                                            activity.getString(R.string.world_import_already_exists)
                                        )
                                    )

                                    e is IOException && e.cause is InvalidPathException -> reject.accept(
                                        AndroidUtils.getLocalizedText(
                                            activity,
                                            activity.getString(R.string.install_new_game_malformed)
                                        )
                                    )

                                    else -> reject.accept(
                                        AndroidUtils.getLocalizedText(
                                            activity,
                                            e.javaClass.name + ": " + e.localizedMessage
                                        )
                                    )
                                }
                            }
                        }, Schedulers.androidUIThread())
                    }
                ).show()
            }
        }, Schedulers.androidUIThread())
    }
}

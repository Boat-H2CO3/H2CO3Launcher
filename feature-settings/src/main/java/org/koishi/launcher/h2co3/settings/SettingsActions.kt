package org.koishi.launcher.h2co3.settings

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import org.koishi.launcher.h2co3.feature.settings.R
import org.koishi.launcher.h2co3.util.RequestCodes
import org.koishi.launcher.h2co3core.util.LauncherPaths
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3core.util.io.FileUtils
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.browser.options.SelectionMode
import org.koishi.launcher.h2co3library.component.ResultListener
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.logging.Level

internal data class ExportResult(
    val message: String,
    val isError: Boolean
)

/**
 * Side-effecting launcher settings actions extracted from the legacy
 * LauncherSettingPage so the Compose screen stays declarative.
 */
internal object SettingsActions {

    private const val ONE_DAY_MS = 1000L * 60 * 60 * 24
    private const val PREFS_NAME = "launcher"
    private const val KEY_CLEAR_CACHE_TIME = "clear_cache"

    fun ensurePeriodicCacheClean(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastClearCacheTime = prefs.getLong(KEY_CLEAR_CACHE_TIME, 0L)
        if (System.currentTimeMillis() - lastClearCacheTime >= 3 * ONE_DAY_MS) {
            clearCacheDirectory()
            prefs.edit().putLong(KEY_CLEAR_CACHE_TIME, System.currentTimeMillis()).apply()
        }
    }

    fun clearCache() {
        clearCacheDirectory()
    }

    private fun clearCacheDirectory() {
        File(LauncherPaths.CACHE_DIR).parentFile?.let { FileUtils.cleanDirectoryQuietly(it) }
    }

    fun exportLogs(context: Context): ExportResult {
        val logFile = File(
            File(LauncherPaths.SHARED_COMMON_DIR).parent,
            "h2co3Launcher-exported-logs-" +
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss")) +
                ".log"
        ).toPath().toAbsolutePath()
        Logging.LOG.info("Exporting logs to $logFile")
        return try {
            Files.write(logFile, Logging.getRawLogs())
            ExportResult(
                message = context.getString(
                    R.string.settings_launcher_launcher_log_export_success,
                    logFile.toString()
                ),
                isError = false
            )
        } catch (e: IOException) {
            Logging.LOG.log(Level.WARNING, "Failed to export logs", e)
            ExportResult(
                message = context.getString(R.string.settings_launcher_launcher_log_export_failed) +
                    "\n" + e,
                isError = true
            )
        }
    }

    fun pickCursor(activity: Activity) {
        val suffix = arrayListOf(".png")
        FileBrowser.Builder(activity)
            .setLibMode(LibMode.FILE_CHOOSER)
            .setSelectionMode(SelectionMode.SINGLE_SELECTION)
            .setSuffix(suffix)
            .create()
            .browse(activity, RequestCodes.SELECT_CURSOR_CODE, ResultListener.Listener { requestCode, resultCode, data ->
                if (requestCode == RequestCodes.SELECT_CURSOR_CODE &&
                    resultCode == Activity.RESULT_OK &&
                    data != null
                ) {
                    val path = FileBrowser.getSelectedFiles(data)?.firstOrNull()
                    if (path != null) {
                        copySelectedFile(activity, Uri.parse(path), path, File(LauncherPaths.FILES_DIR, "cursor.png"))
                    }
                }
            })
    }

    fun pickMenuIcon(activity: Activity) {
        val suffix = arrayListOf(".png", ".gif")
        FileBrowser.Builder(activity)
            .setLibMode(LibMode.FILE_CHOOSER)
            .setSelectionMode(SelectionMode.SINGLE_SELECTION)
            .setSuffix(suffix)
            .create()
            .browse(activity, RequestCodes.SELECT_CURSOR_CODE, ResultListener.Listener { requestCode, resultCode, data ->
                if (requestCode == RequestCodes.SELECT_CURSOR_CODE &&
                    resultCode == Activity.RESULT_OK &&
                    data != null
                ) {
                    val path = FileBrowser.getSelectedFiles(data)?.firstOrNull()
                    if (path != null) {
                        val uri = Uri.parse(path)
                        val mime = activity.contentResolver.getType(uri)
                        val type = when {
                            mime == null -> "png"
                            mime.contains("png") -> "png"
                            mime.contains("gif") -> "gif"
                            else -> mime
                        }
                        copySelectedFile(
                            activity,
                            uri,
                            path,
                            File(LauncherPaths.FILES_DIR, "menu_icon.$type")
                        )
                    }
                }
            })
    }

    fun resetCursor() {
        File(LauncherPaths.FILES_DIR, "cursor.png").delete()
    }

    fun resetMenuIcon() {
        File(LauncherPaths.FILES_DIR, "menu_icon.png").delete()
        File(LauncherPaths.FILES_DIR, "menu_icon.gif").delete()
    }

    fun openLink(context: Context, link: String) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
    }

    /**
     * Copies a document URI into [destDir] and returns the resulting path.
     * Mirrors the legacy AndroidUtils.copyFileToDir helper used by the
     * version icon picker; failures still return the target path.
     */
    fun copyFileToDir(activity: Activity, uri: Uri, destDir: File): String {
        val dest = File(destDir, File(uri.path ?: "").name)
        copyUriToFile(activity, uri, dest)
        return dest.absolutePath
    }

    private fun copySelectedFile(activity: Activity, uri: Uri, path: String, dest: File) {
        if (isDocUri(uri)) {
            copyUriToFile(activity, uri, dest)
        } else {
            try {
                FileUtils.copyFile(File(path), dest)
            } catch (_: IOException) {
            }
        }
    }

    internal fun isDocUri(uri: Uri): Boolean {
        return uri.scheme == ContentResolver.SCHEME_FILE || uri.scheme == ContentResolver.SCHEME_CONTENT
    }

    private fun copyUriToFile(activity: Activity, uri: Uri, dest: File) {
        try {
            val inputStream = activity.contentResolver.openInputStream(uri)
                ?: throw IOException("Failed to open content stream")
            inputStream.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            }
        } catch (_: Exception) {
        }
    }
}

package org.koishi.launcher.h2co3.settings

import android.app.Activity
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.feature.settings.R
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.setting.VersionSetting
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3.util.RequestCodes
import org.koishi.launcher.h2co3core.event.Event
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.util.LauncherPaths
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3core.util.io.FileUtils
import org.koishi.launcher.h2co3core.util.platform.MemoryUtils
import org.koishi.launcher.h2co3launcher.plugins.DriverPlugin
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.browser.options.SelectionMode
import org.koishi.launcher.h2co3library.component.ResultListener
import java.io.File
import java.io.IOException
import java.util.logging.Level

/**
 * App-side hooks that the feature module cannot reference directly because the
 * legacy controller and Java dialogs still live in the application module.
 */
interface VersionSettingsHost {
    fun showJavaDialog(onSelected: (String) -> Unit)
    fun showControllerDialog(currentController: String, onSelected: (String) -> Unit)
    fun onRunDirectoryChange(profile: Profile, versionId: String?)
}

/**
 * State holder for [VersionSettingsScreen]. Owns the current profile/version
 * selection, listens to the version setting's shared/global flag and mirrors
 * the legacy VersionSettingPage lifecycle besides Android view binding.
 */
class VersionSettingsController(
    private val activity: Activity,
    val pageId: Int,
    val globalSetting: Boolean,
    private val host: VersionSettingsHost,
    private val trackRunDirectoryChange: Boolean
) {
    var profile: Profile? by mutableStateOf(null)
        private set
    var versionId: String? by mutableStateOf(null)
        private set
    var versionSetting: VersionSetting? by mutableStateOf(null)
        private set
    var enableSpecificSettings: Boolean by mutableStateOf(globalSetting)
        private set
    var modpack: Boolean by mutableStateOf(false)
        private set
    var usedMemory: Int by mutableIntStateOf(MemoryUtils.getUsedDeviceMemory(activity))
        private set
    var versionIcon: Drawable? by mutableStateOf(if (globalSetting) null else AppEnv.getDrawable("img_grass"))
        private set

    private var lastVersionSetting: VersionSetting? = null
    private var runDirectoryListener: InvalidationListener? = null
    private val usesGlobalListener = InvalidationListener {
        lastVersionSetting?.let { setting ->
            enableSpecificSettings = !setting.isUsesGlobal
        }
    }

    fun loadVersion(profile: Profile, versionId: String?) {
        this.profile = profile
        this.versionId = versionId

        lastVersionSetting?.let { old ->
            old.usesGlobalProperty.removeListener(usesGlobalListener)
            runDirectoryListener?.let { old.isolateGameDirProperty.removeListener(it) }
        }
        runDirectoryListener = null

        if (versionId == null) {
            enableSpecificSettings = true
        }

        val setting = profile.getVersionSetting(versionId)
        setting.checkController()

        modpack = versionId != null && profile.repository.isModpack(versionId)
        usedMemory = MemoryUtils.getUsedDeviceMemory(activity)

        if (trackRunDirectoryChange) {
            val listener = InvalidationListener {
                host.onRunDirectoryChange(profile, versionId)
            }
            runDirectoryListener = listener
            setting.isolateGameDirProperty.addListener(listener)
        }

        // Normalize a stale driver selection against the currently installed
        // driver plugins, matching the legacy page behavior.
        if (setting.driver != "Turnip") {
            var isSelected = false
            for (driver in DriverPlugin.driverList) {
                if (driver.driver == setting.driver) {
                    DriverPlugin.selected = driver
                    setting.driver = driver.driver
                    isSelected = true
                }
            }
            if (!isSelected) {
                setting.driver = "Turnip"
            }
        }

        setting.usesGlobalProperty.addListener(usesGlobalListener)
        if (versionId != null) {
            enableSpecificSettings = !setting.isUsesGlobal
        }

        lastVersionSetting = setting
        versionSetting = setting
        loadIcon()
    }

    fun onResume() {
        usedMemory = MemoryUtils.getUsedDeviceMemory(activity)
    }

    fun showJavaDialog(onSelected: (String) -> Unit) {
        host.showJavaDialog(onSelected)
    }

    fun showControllerDialog(currentController: String, onSelected: (String) -> Unit) {
        host.showControllerDialog(currentController, onSelected)
    }

    fun updateEnableSpecificSettings(enabled: Boolean) {
        val currentProfile = profile
        val currentVersionId = versionId
        if (currentVersionId == null || currentProfile == null) {
            enableSpecificSettings = enabled
            return
        }
        if (enableSpecificSettings == enabled) {
            return
        }
        enableSpecificSettings = enabled
        // Do not call versionSetting.setUsesGlobal directly: the setting might
        // be the shared global instance whose usesGlobal flag must stay true.
        if (enabled) {
            currentProfile.repository.specializeVersionSetting(currentVersionId)
        } else {
            currentProfile.repository.globalizeVersionSetting(currentVersionId)
        }
        Schedulers.androidUIThread().execute {
            loadVersion(currentProfile, currentVersionId)
        }
    }

    fun pickIcon() {
        val currentVersionId = versionId ?: return
        val suffix = arrayListOf(".png")
        FileBrowser.Builder(activity)
            .setLibMode(LibMode.FILE_CHOOSER)
            .setSelectionMode(SelectionMode.SINGLE_SELECTION)
            .setTitle(activity.getString(R.string.settings_icon))
            .setSuffix(suffix)
            .create()
            .browse(
                activity,
                RequestCodes.SELECT_VERSION_ICON_CODE,
                ResultListener.Listener { requestCode, resultCode, data ->
                    if (requestCode == RequestCodes.SELECT_VERSION_ICON_CODE &&
                        resultCode == Activity.RESULT_OK &&
                        data != null
                    ) {
                        val files = FileBrowser.getSelectedFiles(data)
                        if (files != null && files.isNotEmpty()) {
                            var path: String? = files[0]
                            val uri = Uri.parse(path)
                            if (SettingsActions.isDocUri(uri)) {
                                path = SettingsActions.copyFileToDir(
                                    activity,
                                    uri,
                                    File(LauncherPaths.CACHE_DIR)
                                )
                            }
                            if (path != null) {
                                val currentProfile = profile ?: return@Listener
                                val selectedFile = File(path)
                                val iconFile = currentProfile.repository.getVersionIconFile(currentVersionId)
                                try {
                                    FileUtils.copyFile(selectedFile, iconFile)
                                    currentProfile.repository.onVersionIconChanged.fireEvent(Event(this))
                                    loadIcon()
                                } catch (e: IOException) {
                                    Logging.LOG.log(
                                        Level.SEVERE,
                                        "Failed to copy icon file from $selectedFile to $iconFile",
                                        e
                                    )
                                }
                            }
                        }
                    }
                }
            )
    }

    fun deleteIcon() {
        val currentVersionId = versionId ?: return
        val currentProfile = profile ?: return
        val iconFile = currentProfile.repository.getVersionIconFile(currentVersionId)
        if (iconFile.exists()) {
            iconFile.delete()
        }
        currentProfile.repository.onVersionIconChanged.fireEvent(Event(this))
        loadIcon()
    }

    fun dispose() {
        lastVersionSetting?.let { setting ->
            setting.usesGlobalProperty.removeListener(usesGlobalListener)
            runDirectoryListener?.let { setting.isolateGameDirProperty.removeListener(it) }
        }
        runDirectoryListener = null
        lastVersionSetting = null
    }

    private fun loadIcon() {
        val currentProfile = profile
        val currentVersionId = versionId
        versionIcon = if (currentProfile == null || currentVersionId == null) {
            AppEnv.getDrawable("img_grass")
        } else {
            currentProfile.repository.getVersionIconImage(currentVersionId)
        }
    }
}

package org.koishi.launcher.h2co3.ui.version

import android.app.Activity
import android.content.Context
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.activity.H2CO3MainActivity
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.UIManager
import org.koishi.launcher.h2co3.util.RequestCodes
import org.koishi.launcher.h2co3.version.AddProfileController
import org.koishi.launcher.h2co3.version.AddProfileHost
import org.koishi.launcher.h2co3.version.AddProfileScreen
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog
import java.io.File

/**
 * Compose replacement for the legacy new-profile dialog.
 */
class AddProfileDialog(context: Context) : H2CO3LauncherDialog(context) {

    init {
        setCancelable(false)
        val host = object : AddProfileHost {
            override fun profileExists(name: String): Boolean =
                Profiles.getProfiles().any { it.name == name }

            override fun addProfile(name: String, path: String) {
                Profiles.getProfiles().add(Profile(name, File(path)))
                H2CO3MainActivity.getInstance().uiManager.mainUI.refreshProfile()
            }

            override fun pickFolder(onPicked: (String) -> Unit) {
                val builder = FileBrowser.Builder(context)
                builder.setLibMode(LibMode.FOLDER_CHOOSER)
                builder.setTitle(context.getString(R.string.profile_select))
                builder.create().browse(
                    UIManager.instance.mainUI.activity,
                    RequestCodes.SELECT_PROFILE_CODE
                ) { requestCode, resultCode, data ->
                    if (requestCode == RequestCodes.SELECT_PROFILE_CODE &&
                        resultCode == Activity.RESULT_OK &&
                        data != null
                    ) {
                        val strings = FileBrowser.getSelectedFiles(data)
                        if (strings.isNotEmpty()) onPicked(strings[0])
                    }
                }
            }
        }
        val controller = AddProfileController(host, onCreated = { dismiss() })
        setContentView(
            ComposePage.createDialogView(this) {
                AddProfileScreen(controller = controller, onCancel = { dismiss() })
            }
        )
    }
}

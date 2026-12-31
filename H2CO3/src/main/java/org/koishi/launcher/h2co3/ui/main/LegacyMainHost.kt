package org.koishi.launcher.h2co3.ui.main

import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.feature.main.R as FeatureMainR
import org.koishi.launcher.h2co3.game.JarExecutorHelper
import org.koishi.launcher.h2co3.main.MainHost
import org.koishi.launcher.h2co3.setting.Controllers
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.ui.account.AccountDialog
import org.koishi.launcher.h2co3.ui.version.VersionSelectionDialog
import org.koishi.launcher.h2co3.ui.version.Versions
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge
import org.koishi.launcher.h2co3launcher.plugins.DriverPlugin
import org.koishi.launcher.h2co3launcher.plugins.RendererPlugin
import org.koishi.launcher.h2co3library.R as UiKitR
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherEditText

/**
 * App-side [MainHost]: keeps the legacy version selection dialog,
 * game launch, and Jar runner working while the main screen itself is Compose.
 */
class LegacyMainHost(private val activity: BaseActivity) : MainHost {

    override fun showAccountDialog() {
        runOnMain {
            AccountDialog(activity).show()
        }
    }

    fun refreshProfile() {
        // The Compose version selection dialog refreshes on AddProfileDialog dismissal.
    }

    override fun showVersionDialog() {
        runOnMain {
            VersionSelectionDialog(activity).show()
        }
    }

    override fun launchGame() {
        if (!Controllers.isInitialized()) return
        val profile = Profiles.getSelectedProfile() ?: return
        val setting = profile.getVersionSetting(profile.getSelectedVersion())
        RendererPlugin.rendererList.forEach { renderer ->
            if (renderer.des == setting.customRenderer) {
                RendererPlugin.selected = renderer
            }
        }
        DriverPlugin.driverList.forEach { driver ->
            if (driver.driver == setting.driver) {
                DriverPlugin.selected = driver
            }
        }
        H2CO3LauncherBridge.BACKEND_IS_H2CO3 = true
        Versions.launch(activity, profile)
    }

    override fun startJarExecutor() {
        JarExecutorHelper.start(activity, activity)
    }

    override fun showJarExecuteDialog() {
        runOnMain {
            val dialogView = LayoutInflater.from(activity).inflate(R.layout.edit_text, null)
            val edit = dialogView.findViewById<H2CO3LauncherEditText>(android.R.id.text1)
            edit.hint = "-jar xxx"
            edit.setLines(1)
            edit.setMaxLines(1)
            MaterialAlertDialogBuilder(activity)
                .setTitle(FeatureMainR.string.jar_execute_custom_args)
                .setView(dialogView)
                .setPositiveButton(UiKitR.string.dialog_positive) { _, _ ->
                    JarExecutorHelper.exec(
                        activity,
                        null,
                        JarExecutorHelper.getJava(null),
                        edit.text.toString()
                    )
                }
                .setNegativeButton(UiKitR.string.dialog_negative, null)
                .create()
                .show()
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            activity.runOnUiThread { block() }
        }
    }
}

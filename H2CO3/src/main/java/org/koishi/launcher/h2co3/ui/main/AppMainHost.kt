package org.koishi.launcher.h2co3.ui.main

import android.os.Looper
import org.koishi.launcher.h2co3.game.JarExecutorHelper
import org.koishi.launcher.h2co3.main.MainHost
import org.koishi.launcher.h2co3.setting.Controllers
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.ui.account.AccountDialog
import org.koishi.launcher.h2co3.ui.version.VersionSelectionDialog
import org.koishi.launcher.h2co3.ui.version.Versions
import com.mio.manager.RendererManager
import com.mio.plugin.DriverPlugin
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge
import org.koishi.launcher.h2co3launcher.plugins.RendererPlugin
import org.koishi.launcher.h2co3.component.BaseActivity

/**
 * App-side [MainHost]: keeps the existing version selection dialog,
 * game launch, and Jar runner working while the main screen itself is Compose.
 */
class AppMainHost(private val activity: BaseActivity) : MainHost {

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
        RendererManager.init(activity)
        // CUSTOM 旧插件路径仍回填 backend 选中项；驱动回填走新框架，启动时由 GameRepository 同步 backend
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
        Versions.launch(activity, profile)
    }

    override fun startJarExecutor() {
        JarExecutorHelper.start(activity, activity)
    }

    override fun showJarExecuteDialog() {
        runOnMain {
            JarExecuteDialog(activity).show()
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

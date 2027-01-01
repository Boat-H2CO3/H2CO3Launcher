package org.koishi.launcher.h2co3.ui.setting

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.settings.AboutController
import org.koishi.launcher.h2co3.settings.AboutHost
import org.koishi.launcher.h2co3.settings.AboutScreen
import org.koishi.launcher.h2co3.settings.CommunityController
import org.koishi.launcher.h2co3.settings.CommunityHost
import org.koishi.launcher.h2co3.settings.CommunityScreen
import org.koishi.launcher.h2co3.settings.HelpController
import org.koishi.launcher.h2co3.settings.HelpHost
import org.koishi.launcher.h2co3.settings.HelpScreen
import org.koishi.launcher.h2co3.settings.LauncherSettingsScreen
import org.koishi.launcher.h2co3.settings.SettingShellController
import org.koishi.launcher.h2co3.settings.SettingShellScreen
import org.koishi.launcher.h2co3.settings.VersionSettingsScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.manage.createVersionSettingsController
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonUI
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private const val PAGE_ID_SETTING_GAME = 15030

private class SettingUIHost(
    private val context: Context
) {
    val shellController = SettingShellController { index -> onTabSelected(index) }
    val versionSettingsController =
        createVersionSettingsController(context, PAGE_ID_SETTING_GAME, true)

    private val helpController = HelpController(
        context,
        object : HelpHost {
            override fun openLink(url: String) {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    )

    private val communityController = CommunityController(
        object : CommunityHost {
            override fun openDiscord() {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DISCORD_URL)))
            }

            override fun joinQQGroup() {
                val intent = Intent().setData(
                    Uri.parse(
                        "mqqopensdkapi://bizAgent/qm/qr?url=http%3A%2F%2Fqm.qq.com%2Fcgi-bin%2Fqm%2Fqr%3Ffrom%3Dapp%26p%3Dandroid%26jump_from%3Dwebapi%26k%3D" +
                            QQ_GROUP_KEY
                    )
                )
                try {
                    context.startActivity(intent)
                } catch (_: Exception) {
                    // Keep parity with the legacy page: ignore failures when QQ is unavailable.
                }
            }
        }
    )

    private val aboutController = AboutController(
        object : AboutHost {
            override fun openLink(url: String) {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    )

    fun loadSelectedVersion() {
        versionSettingsController.loadVersion(Profiles.getSelectedProfile(), null)
    }

    fun onTabSelected(index: Int) {
        if (index == 0) {
            loadSelectedVersion()
        }
    }

    fun onResume() {
        versionSettingsController.onResume()
    }

    fun dispose() {
        versionSettingsController.dispose()
    }

    @androidx.compose.runtime.Composable
    fun Content() {
        SettingShellScreen(controller = shellController) {
            when (shellController.selectedIndex) {
                1 -> LauncherSettingsScreen(activity = context as Activity)
                2 -> HelpScreen(controller = helpController)
                3 -> CommunityScreen(controller = communityController)
                4 -> AboutScreen(controller = aboutController)
                else -> VersionSettingsScreen(controller = versionSettingsController)
            }
        }
    }

    private companion object {
        const val DISCORD_URL = "https://discord.gg/ffhvuXTwyV"
        const val QQ_GROUP_KEY = "9_Mnxe5x1l6L7giLuRYQyBh0iWBgCUbw"
    }
}

/**
 * Compose settings tab: the five top tabs and their pages are rendered directly
 * by Compose without the legacy page manager container.
 */
class SettingUI private constructor(
    context: Context,
    parent: H2CO3LauncherUILayout,
    private val host: SettingUIHost
) : H2CO3LauncherCommonUI(
    context,
    parent,
    ComposePage.createView(context) {
        host.Content()
    }
) {

    constructor(context: Context, parent: H2CO3LauncherUILayout) : this(
        context,
        parent,
        SettingUIHost(context)
    )

    override fun onStart() {
        super.onStart()
        host.loadSelectedVersion()
    }

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onResume() {
        super.onResume()
        host.onResume()
    }

    override fun onDestroy() {
        super.onDestroy()
        host.dispose()
    }
}

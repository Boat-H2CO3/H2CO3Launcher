package org.koishi.launcher.h2co3.ui.setting

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.koishi.launcher.h2co3.settings.CommunityController
import org.koishi.launcher.h2co3.settings.CommunityHost
import org.koishi.launcher.h2co3.settings.CommunityScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout

private class CommunityPageHost(
    private val context: Context
) : CommunityHost {
    override fun openDiscord() {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DISCORD_URL)))
    }

    override fun joinQQGroup() {
        val intent = Intent().setData(
            Uri.parse("mqqopensdkapi://bizAgent/qm/qr?url=http%3A%2F%2Fqm.qq.com%2Fcgi-bin%2Fqm%2Fqr%3Ffrom%3Dapp%26p%3Dandroid%26jump_from%3Dwebapi%26k%3D" + QQ_GROUP_KEY)
        )
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            // Keep parity with the legacy page: ignore failures when QQ is unavailable.
        }
    }

    private companion object {
        const val DISCORD_URL = "https://discord.gg/ffhvuXTwyV"
        const val QQ_GROUP_KEY = "9_Mnxe5x1l6L7giLuRYQyBh0iWBgCUbw"
    }
}

private class CommunityPageDeps(
    val controller: CommunityController
)

private fun createCommunityPageDeps(context: Context): CommunityPageDeps {
    return CommunityPageDeps(CommunityController(CommunityPageHost(context)))
}

class CommunityPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    deps: CommunityPageDeps
) : H2CO3LauncherCommonPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        CommunityScreen(controller = deps.controller)
    }
) {
    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout
    ) : this(context, id, parent, createCommunityPageDeps(context))

    override fun refresh(vararg param: Any?): Task<*>? = null
}

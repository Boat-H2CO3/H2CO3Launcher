package org.koishi.launcher.h2co3.ui.version

import android.content.Context
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.version.VersionSelectionController
import org.koishi.launcher.h2co3.version.VersionSelectionHost
import org.koishi.launcher.h2co3.version.VersionSelectionScreen
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Compose replacement for the legacy version selection dialog.
 */
class VersionSelectionDialog(context: Context) : H2CO3LauncherDialog(context) {

    private val controller: VersionSelectionController

    init {
        val host = object : VersionSelectionHost {
            override fun addProfile(onClosed: () -> Unit) {
                val dialog = AddProfileDialog(context)
                dialog.setOnDismissListener { onClosed() }
                dialog.show()
            }

            override fun deleteVersion(profile: Profile, version: String) {
                Versions.deleteVersion(context, profile, version)
            }
        }
        controller = VersionSelectionController(host)
        setOnDismissListener { controller.dispose() }
        setContentView(
            ComposePage.createDialogView(this) {
                VersionSelectionScreen(controller = controller)
            }
        )
    }
}

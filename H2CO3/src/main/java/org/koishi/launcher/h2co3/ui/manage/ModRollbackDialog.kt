package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.manage.ModRollbackScreen
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.mod.LocalModFile
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Compose replacement for the legacy mod rollback version picker dialog.
 */
class ModRollbackDialog(
    context: Context,
    private val oldVersions: List<LocalModFile>,
    private val callback: Callback
) : H2CO3LauncherDialog(context) {

    interface Callback {
        fun onOldVersionSelect(localModFile: LocalModFile)
    }

    init {
        setCancelable(false)
        setContentView(
            ComposePage.createDialogView(this) {
                ModRollbackScreen(
                    versions = oldVersions.map { it.version ?: "" },
                    onSelect = { index ->
                        dismiss()
                        oldVersions.getOrNull(index)?.let(callback::onOldVersionSelect)
                    },
                    onCancel = { dismiss() }
                )
            }
        )
    }
}

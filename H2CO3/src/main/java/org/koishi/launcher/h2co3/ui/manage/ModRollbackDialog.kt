package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import android.content.Context
import org.koishi.launcher.h2co3.manage.ModRollbackScreen
import org.koishi.launcher.h2co3core.mod.LocalModFile

/**
 * Compose replacement for the legacy mod rollback version picker dialog.
 */
class ModRollbackDialog(
    context: Context,
    private val oldVersions: List<LocalModFile>,
    private val callback: Callback
) : H2CO3ComposeDialog(context) {

    interface Callback {
        fun onOldVersionSelect(localModFile: LocalModFile)
    }

    init {
        setCancelable(false)
        setDialogContent {
                ModRollbackScreen(
                    versions = oldVersions.map { it.version ?: "" },
                    onSelect = { index ->
                        dismiss()
                        oldVersions.getOrNull(index)?.let(callback::onOldVersionSelect)
                    },
                    onCancel = { dismiss() }
                )
        }
    }
}

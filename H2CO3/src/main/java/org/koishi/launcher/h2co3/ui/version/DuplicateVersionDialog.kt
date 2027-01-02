package org.koishi.launcher.h2co3.ui.version

import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import android.content.Context
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.game.H2CO3LauncherGameRepository
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.version.DuplicateVersionController
import org.koishi.launcher.h2co3.version.DuplicateVersionHost
import org.koishi.launcher.h2co3.version.DuplicateVersionScreen
import org.koishi.launcher.h2co3core.util.FutureCallback
import java.util.ArrayList
import java.util.function.Consumer

/**
 * Compose replacement for the legacy version duplicate dialog.
 */
class DuplicateVersionDialog(
    context: Context,
    profile: Profile,
    version: String,
    callback: FutureCallback<ArrayList<Object>>
) : H2CO3ComposeDialog(context) {

    init {
        setCancelable(false)
        val host = object : DuplicateVersionHost {
            override fun validateName(name: String): String? = when {
                profile.repository.versionIdConflicts(name) -> context.getString(R.string.install_new_game_already_exists)
                !H2CO3LauncherGameRepository.isValidVersionId(name) -> context.getString(R.string.install_new_game_malformed)
                else -> null
            }

            override fun duplicate(
                name: String,
                saveSettings: Boolean,
                onResolved: () -> Unit,
                onRejected: (String) -> Unit
            ) {
                val result = ArrayList<Any>()
                result.add(name)
                result.add(saveSettings)
                @Suppress("UNCHECKED_CAST")
                callback.call(result as ArrayList<Object>, Runnable { onResolved() }, Consumer { onRejected(it) })
            }
        }
        val controller = DuplicateVersionController(version, host, onSuccess = { dismiss() })
        setDialogContent {
                DuplicateVersionScreen(controller = controller, onCancel = { dismiss() })
        }
    }
}

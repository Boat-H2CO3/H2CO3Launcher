package org.koishi.launcher.h2co3.ui.version

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv

/**
 * App-side validation and duplicate callback bridge.
 */
interface DuplicateVersionHost {
    /** Returns a localized error message when [name] is invalid/conflicting, else null. */
    fun validateName(name: String): String?

    fun duplicate(
        name: String,
        saveSettings: Boolean,
        onResolved: () -> Unit,
        onRejected: (String) -> Unit
    )
}

class DuplicateVersionController(
    initialName: String,
    private val host: DuplicateVersionHost,
    private val onSuccess: () -> Unit
) {
    var name by mutableStateOf(initialName)
    var saveSettings by mutableStateOf(false)
    var loading by mutableStateOf(false)
        private set

    fun submit() {
        if (loading) return
        if (name.isBlank()) {
            AppEnv.showToast(AppEnv.getString("input_not_empty"))
            return
        }
        val error = host.validateName(name)
        if (error != null) {
            AppEnv.showToast(error)
            return
        }
        loading = true
        host.duplicate(
            name,
            saveSettings,
            {
                loading = false
                onSuccess()
            },
            { message ->
                loading = false
                if (message.isNotEmpty()) AppEnv.showToast(message)
            }
        )
    }
}

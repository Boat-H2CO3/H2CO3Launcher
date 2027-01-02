package org.koishi.launcher.h2co3.ui.manage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv

/**
 * Owns the world-import rename dialog state. Installation itself stays behind
 * [submitHandler], supplied by the legacy callback in the app module.
 */
class WorldNameController(
    initialName: String,
    private val submitHandler: (String, () -> Unit, (String) -> Unit) -> Unit,
    private val onSuccess: () -> Unit
) {
    var name by mutableStateOf(initialName)
    var loading by mutableStateOf(false)
        private set

    fun submit() {
        if (loading) return
        loading = true
        submitHandler(
            name,
            {
                loading = false
                onSuccess()
            },
            { message ->
                loading = false
                if (message.isNotEmpty()) {
                    AppEnv.showToast(message)
                }
            }
        )
    }
}

package org.koishi.launcher.h2co3.ui.version

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv

class RenameVersionController(
    initialName: String,
    private val onRename: (String, () -> Unit, (String) -> Unit) -> Unit,
    private val onSuccess: (String) -> Unit
) {
    var name by mutableStateOf(initialName)
    var loading by mutableStateOf(false)
        private set

    fun submit() {
        if (loading) return
        loading = true
        val submittedName = name
        onRename(
            submittedName,
            {
                loading = false
                onSuccess(submittedName)
            },
            { message ->
                loading = false
                if (message.isNotEmpty()) AppEnv.showToast(message)
            }
        )
    }
}

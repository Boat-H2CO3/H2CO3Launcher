package org.koishi.launcher.h2co3.ui.download

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.util.platform.OperatingSystem

class DownloadAddonController(
    initialName: String,
    private val onPositive: (String) -> Unit,
    private val onSuccess: () -> Unit
) {
    var name by mutableStateOf(initialName)

    fun submit() {
        if (!OperatingSystem.isNameValid(name)) {
            AppEnv.showToast(AppEnv.getString("install_new_game_malformed"))
            return
        }
        onPositive(name)
        onSuccess()
    }
}

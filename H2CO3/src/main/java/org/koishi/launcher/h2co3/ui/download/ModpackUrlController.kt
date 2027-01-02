package org.koishi.launcher.h2co3.ui.download

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3core.util.StringUtils

class ModpackUrlController(
    private val onPositive: (String) -> Unit,
    private val onSuccess: () -> Unit
) {
    var url by mutableStateOf("")

    fun submit() {
        if (StringUtils.isNotBlank(url)) {
            onPositive(url)
            onSuccess()
        }
    }
}

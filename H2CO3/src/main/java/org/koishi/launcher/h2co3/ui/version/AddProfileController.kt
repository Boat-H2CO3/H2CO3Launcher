package org.koishi.launcher.h2co3.ui.version

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv

/**
 * App-side profile storage and folder picker bridge.
 */
interface AddProfileHost {
    fun profileExists(name: String): Boolean

    fun addProfile(name: String, path: String)

    fun pickFolder(onPicked: (String) -> Unit)
}

class AddProfileController(
    private val host: AddProfileHost,
    private val onCreated: () -> Unit
) {
    var name by mutableStateOf("")
    var path by mutableStateOf("")

    fun pickPath() {
        host.pickFolder { picked -> path = picked }
    }

    fun submit() {
        if (name.isBlank() || path.isBlank()) {
            AppEnv.showToast(AppEnv.getString("input_not_empty"))
            return
        }
        if (host.profileExists(name)) {
            AppEnv.showToast(AppEnv.getString("profile_already_exist"))
            return
        }
        host.addProfile(name, path)
        onCreated()
    }
}

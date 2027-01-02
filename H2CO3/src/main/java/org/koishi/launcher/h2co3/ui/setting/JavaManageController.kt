package org.koishi.launcher.h2co3.ui.setting

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3core.game.JavaVersion
import org.koishi.launcher.h2co3core.util.LauncherPaths
import org.koishi.launcher.h2co3core.util.java.JavaManager
import java.io.File

/**
 * Host bridge for Java management actions that still depend on legacy
 * Android helpers (file browser, archive extraction and warning dialogs).
 */
interface JavaManageHost {
    fun importJava(onLoadingChanged: (Boolean) -> Unit, onJavaListChanged: () -> Unit)
}

class JavaManageController(
    private val host: JavaManageHost,
    private val onSelected: (String) -> Unit,
    private val onDismiss: () -> Unit
) {
    var versions by mutableStateOf<List<JavaVersion>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var pendingRemove by mutableStateOf<JavaVersion?>(null)
        private set
    private var disposed = false

    init {
        refresh()
    }

    fun refresh() {
        if (disposed) return
        versions = JavaManager.javaList
            .filter { !it.isAuto }
            .sortedWith(JAVA_VERSION_COMPARATOR)
    }

    fun isInternal(version: JavaVersion): Boolean {
        return File(LauncherPaths.JAVA_PATH, version.name)
            .toPath()
            .resolve("version")
            .toFile()
            .exists()
    }

    fun select(version: JavaVersion) {
        if (loading) return
        onSelected(version.name)
        onDismiss()
    }

    fun selectAuto() {
        if (loading) return
        onSelected("Auto")
        onDismiss()
    }

    fun requestRemove(version: JavaVersion) {
        if (loading || isInternal(version)) return
        pendingRemove = version
    }

    fun confirmRemove() {
        val target = pendingRemove ?: return
        pendingRemove = null
        JavaManager.remove(target.name)
        refresh()
    }

    fun cancelRemove() {
        pendingRemove = null
    }

    fun importJava() {
        if (loading || disposed) return
        host.importJava(::onLoadingChanged, ::refresh)
    }

    fun cancel() {
        if (loading) return
        onDismiss()
    }

    fun onLoadingChanged(value: Boolean) {
        if (disposed) return
        loading = value
    }

    fun dispose() {
        disposed = true
    }

    companion object {
        internal val JAVA_VERSION_COMPARATOR = Comparator<JavaVersion> { v1, v2 ->
            val parts1 = v1.versionName.split('.').map { it.toIntOrNull() ?: 0 }
            val parts2 = v2.versionName.split('.').map { it.toIntOrNull() ?: 0 }
            val maxLength = maxOf(parts1.size, parts2.size)
            for (i in 0 until maxLength) {
                val p1 = parts1.getOrElse(i) { 0 }
                val p2 = parts2.getOrElse(i) { 0 }
                if (p1 != p2) return@Comparator p1.compareTo(p2)
            }
            0
        }
    }
}

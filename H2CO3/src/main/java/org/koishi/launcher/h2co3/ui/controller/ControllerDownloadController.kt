package org.koishi.launcher.h2co3.ui.controller

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv

data class ControllerDownloadHeader(
    val name: String,
    val categoriesText: String,
    val introduction: String,
    val iconUrl: String
)

data class ControllerDownloadVersion(
    val versionCode: Int,
    val versionName: String
)

data class ControllerDownloadDetail(
    val author: String,
    val latestVersionCode: Int,
    val latestVersionName: String,
    val deviceText: String,
    val description: String,
    val screenshotUrls: List<String>,
    val history: List<ControllerDownloadVersion>
)

interface ControllerDownloadHost {
    fun loadDetail(
        onLoaded: (ControllerDownloadDetail) -> Unit,
        onFailed: () -> Unit
    )

    fun downloadVersion(versionCode: Int)
}

/**
 * State and actions for the controller repository detail/download page.
 */
class ControllerDownloadController(
    val header: ControllerDownloadHeader,
    private val host: ControllerDownloadHost
) {
    var loading by mutableStateOf(true)
        private set
    var failed by mutableStateOf(false)
        private set
    var detail by mutableStateOf<ControllerDownloadDetail?>(null)
        private set
    var showHistory by mutableStateOf(false)
        private set

    fun load() {
        loading = true
        failed = false
        host.loadDetail(
            onLoaded = {
                detail = it
                loading = false
                failed = false
            },
            onFailed = {
                loading = false
                failed = true
            }
        )
    }

    fun openHistory() {
        val current = detail ?: return
        if (current.history.isEmpty()) {
            AppEnv.showToast(AppEnv.getString("control_download_history_empty"))
        } else {
            showHistory = true
        }
    }

    fun dismissHistory() {
        showHistory = false
    }

    fun selectHistory(versionCode: Int) {
        showHistory = false
        host.downloadVersion(versionCode)
    }

    fun downloadLatest() {
        val current = detail ?: return
        host.downloadVersion(current.latestVersionCode)
    }
}

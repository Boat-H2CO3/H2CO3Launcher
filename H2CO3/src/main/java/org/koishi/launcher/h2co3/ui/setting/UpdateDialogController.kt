package org.koishi.launcher.h2co3.ui.setting

data class UpdateDialogContent(
    val versionName: String,
    val date: String,
    val typeDisplay: String,
    val description: String
)

interface UpdateDialogHost {
    fun ignoreVersion()
    fun downloadUpdate()
    fun openNetdisk()
    fun dismissDialog()
}

class UpdateDialogController(
    private val host: UpdateDialogHost,
    val content: UpdateDialogContent
) {
    fun ignore() {
        host.ignoreVersion()
    }

    fun download() {
        host.downloadUpdate()
    }

    fun openNetdisk() {
        host.openNetdisk()
    }

    fun cancel() {
        host.dismissDialog()
    }
}

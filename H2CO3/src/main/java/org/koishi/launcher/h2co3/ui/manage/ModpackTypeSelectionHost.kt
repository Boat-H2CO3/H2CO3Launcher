package org.koishi.launcher.h2co3.ui.manage

/**
 * App-side host bridge opening the legacy modpack export info page.
 */
interface ModpackTypeSelectionHost {
    fun openModpackInfo(type: String)

    companion object {
        const val TYPE_MCBBS = "mcbbs"
        const val TYPE_MULTIMC = "multimc"
        const val TYPE_SERVER = "server"
    }
}

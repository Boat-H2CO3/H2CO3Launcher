package org.koishi.launcher.h2co3.ui.setting

import org.koishi.launcher.h2co3.util.AppEnv

data class AboutLink(
    val label: String,
    val url: String
)

/**
 * App-side action for opening links from the about page.
 */
interface AboutHost {
    fun openLink(url: String)
}

/**
 * Static link list and description for the about page.
 */
class AboutController(
    private val host: AboutHost
) {
    val links: List<AboutLink> = listOf(
        AboutLink(AppEnv.getString("about_launcher"), "https://h2co3Launcher-team.github.io/"),
        AboutLink(AppEnv.getString("about_developer"), "https://github.com/Boat-H2CO3"),
        AboutLink(AppEnv.getString("about_sponsor"), "https://afdian.com/@tungs"),
        AboutLink(AppEnv.getString("about_source"), "https://github.com/Boat-H2CO3/H2CO3Launcher")
    )

    val description: String = AppEnv.getString("about_desc")

    fun openLink(link: AboutLink) {
        host.openLink(link.url)
    }
}

/**
 * App-side actions for opening the community links.
 */
interface CommunityHost {
    fun openDiscord()

    fun joinQQGroup()
}

/**
 * Static labels and actions for the community page.
 */
class CommunityController(
    private val host: CommunityHost
) {
    val hint: String = AppEnv.getString("community_hint")
    val discordLabel: String = AppEnv.getString("community_discord")
    val qqLabel: String = AppEnv.getString("community_qq")

    fun openDiscord() {
        host.openDiscord()
    }

    fun joinQQGroup() {
        host.joinQQGroup()
    }
}

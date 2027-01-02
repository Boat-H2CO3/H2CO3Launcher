package org.koishi.launcher.h2co3.ui.main

/**
 * Host bridge from the Compose main screen to legacy launcher functionality
 * that is not migrated yet (account/version dialogs, game launch, Jar runner).
 */
interface MainHost {
    fun showAccountDialog()
    fun showVersionDialog()
    fun launchGame()
    fun startJarExecutor()
    fun showJarExecuteDialog()
}

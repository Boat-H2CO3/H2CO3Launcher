package org.koishi.launcher.h2co3.ui.setting


import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Tab selection state for the settings shell. The application shell keeps
 * ownership of the pages and switches them when a tab is selected.
 */
class SettingShellController(
    private val onTabSelected: (Int) -> Unit
) {
    var selectedIndex by mutableIntStateOf(0)
        private set

    fun selectTab(index: Int) {
        if (index == selectedIndex || index !in 0 until TAB_COUNT) return
        selectedIndex = index
        onTabSelected(index)
    }

    /**
     * Synchronizes the selected tab from an external NavController back stack
     * change (e.g. system back pop) without re-triggering navigation callbacks.
     */
    fun syncSelection(index: Int) {
        if (index in 0 until TAB_COUNT) {
            selectedIndex = index
        }
    }

    companion object {
        const val TAB_COUNT = 5
    }
}

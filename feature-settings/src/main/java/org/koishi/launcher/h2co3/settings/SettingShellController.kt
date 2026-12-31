package org.koishi.launcher.h2co3.settings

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

    companion object {
        const val TAB_COUNT = 5
    }
}

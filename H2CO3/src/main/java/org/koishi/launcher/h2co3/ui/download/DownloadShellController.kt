package org.koishi.launcher.h2co3.ui.download

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Tab selection state for the download shell. The application shell keeps
 * ownership of the pages and switches them when a tab is selected.
 */
class DownloadShellController(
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
     * Updates the highlighted sub-tab without re-triggering navigation (used
     * when Navigation back stack pop returns to a root sub-tab).
     */
    fun syncSelection(index: Int) {
        if (index !in 0 until TAB_COUNT) return
        selectedIndex = index
    }

    companion object {
        const val TAB_COUNT = 6
    }
}

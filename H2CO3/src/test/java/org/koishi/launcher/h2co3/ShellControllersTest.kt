package org.koishi.launcher.h2co3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koishi.launcher.h2co3.ui.download.DownloadShellController
import org.koishi.launcher.h2co3.ui.manage.ManageShellController
import org.koishi.launcher.h2co3.ui.setting.SettingShellController

/**
 * Unit tests for the tab shell selection controllers used by the launcher shell.
 * Exercises Compose mutableIntStateOf and selection invariants on the JVM.
 */
class ShellControllersTest {

    @Test
    fun manageTabCountMatchesShellContract() {
        assertEquals(5, ManageShellController.TAB_COUNT)
    }

    @Test
    fun downloadTabCountMatchesShellContract() {
        assertEquals(6, DownloadShellController.TAB_COUNT)
    }

    @Test
    fun settingTabCountMatchesShellContract() {
        assertEquals(5, SettingShellController.TAB_COUNT)
    }

    @Test
    fun manageInitialSelectionIsZeroWithoutCallback() {
        val events = mutableListOf<Int>()
        val controller = ManageShellController { events.add(it) }
        assertEquals(0, controller.selectedIndex)
        assertTrue(events.isEmpty())
    }

    @Test
    fun manageSelectsEachValidTabOnce() {
        val events = mutableListOf<Int>()
        val controller = ManageShellController { events.add(it) }
        for (index in 1 until ManageShellController.TAB_COUNT) {
            controller.selectTab(index)
            assertEquals(index, controller.selectedIndex)
        }
        assertEquals(listOf(1, 2, 3, 4), events)
    }

    @Test
    fun manageIgnoresDuplicateSelection() {
        val events = mutableListOf<Int>()
        val controller = ManageShellController { events.add(it) }
        controller.selectTab(2)
        controller.selectTab(2)
        controller.selectTab(0)
        controller.selectTab(0)
        assertEquals(0, controller.selectedIndex)
        assertEquals(listOf(2, 0), events)
    }

    @Test
    fun manageIgnoresOutOfBoundsIndices() {
        val events = mutableListOf<Int>()
        val controller = ManageShellController { events.add(it) }
        controller.selectTab(-1)
        controller.selectTab(ManageShellController.TAB_COUNT)
        controller.selectTab(Int.MAX_VALUE)
        controller.selectTab(Int.MIN_VALUE)
        assertEquals(0, controller.selectedIndex)
        assertTrue(events.isEmpty())
    }

    @Test
    fun downloadSelectsValidRangeAndRejectsOutOfBounds() {
        val events = mutableListOf<Int>()
        val controller = DownloadShellController { events.add(it) }
        controller.selectTab(5)
        assertEquals(5, controller.selectedIndex)
        controller.selectTab(6)
        controller.selectTab(-1)
        assertEquals(5, controller.selectedIndex)
        assertEquals(listOf(5), events)
    }

    @Test
    fun downloadIgnoresDuplicateSelection() {
        val events = mutableListOf<Int>()
        val controller = DownloadShellController { events.add(it) }
        controller.selectTab(3)
        controller.selectTab(3)
        assertEquals(listOf(3), events)
    }

    @Test
    fun settingSelectsValidRangeAndRejectsOutOfBounds() {
        val events = mutableListOf<Int>()
        val controller = SettingShellController { events.add(it) }
        controller.selectTab(4)
        controller.selectTab(5)
        controller.selectTab(-1)
        assertEquals(4, controller.selectedIndex)
        assertEquals(listOf(4), events)
    }

    @Test
    fun settingIgnoresDuplicateSelection() {
        val events = mutableListOf<Int>()
        val controller = SettingShellController { events.add(it) }
        controller.selectTab(1)
        controller.selectTab(1)
        controller.selectTab(0)
        controller.selectTab(0)
        assertEquals(0, controller.selectedIndex)
        assertEquals(listOf(1, 0), events)
    }

    @Test
    fun settingSyncSelectionUpdatesSelectionWithoutCallback() {
        val events = mutableListOf<Int>()
        val controller = SettingShellController { events.add(it) }
        controller.selectTab(2)
        controller.syncSelection(0)
        assertEquals(0, controller.selectedIndex)
        assertEquals(listOf(2), events)

        controller.syncSelection(-1)
        controller.syncSelection(99)
        assertEquals(0, controller.selectedIndex)
    }
}

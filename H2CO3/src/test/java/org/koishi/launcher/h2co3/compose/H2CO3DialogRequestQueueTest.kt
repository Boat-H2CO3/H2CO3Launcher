package org.koishi.launcher.h2co3.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koishi.launcher.h2co3.compose.dialog.DialogRequestQueue

class H2CO3DialogRequestQueueTest {

    @Test
    fun addUniqueDeduplicatesAndPreservesStackOrder() {
        val queue = DialogRequestQueue<String>()
        assertTrue(queue.addUnique("login"))
        assertTrue(queue.addUnique("character-selector"))
        assertFalse(queue.addUnique("login"))
        assertEquals(2, queue.size)
        assertEquals(listOf("login", "character-selector"), queue.items)
    }

    @Test
    fun dismissRemovesRequestedItemLeavingUnderlyingDialogVisible() {
        val queue = DialogRequestQueue<String>()
        queue.addUnique("create-account")
        queue.addUnique("alert-error")
        assertTrue(queue.remove("alert-error"))
        assertEquals(listOf("create-account"), queue.items)
        assertFalse(queue.remove("not-present"))
        assertEquals(1, queue.size)
    }

    @Test
    fun clearDropsAllPendingAndVisibleRequests() {
        val queue = DialogRequestQueue<Int>()
        queue.addUnique(1)
        queue.addUnique(2)
        queue.clear()
        assertEquals(0, queue.size)
        assertTrue(queue.items.isEmpty())
    }
}

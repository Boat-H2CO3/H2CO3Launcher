package org.koishi.launcher.h2co3.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koishi.launcher.h2co3.compose.event.H2CO3DialogQueue

class H2CO3DialogQueueTest {

    @Test
    fun emptyQueueCurrentIsNullAndDismissIsNoOp() {
        val queue = H2CO3DialogQueue<String>()
        assertTrue(queue.isEmpty)
        assertNull(queue.current)
        assertNull(queue.dismissCurrent())
        assertEquals(0, queue.size)
    }

    @Test
    fun enqueueSetsCurrentImmediatelyAndPreservesFifoOrder() {
        val queue = H2CO3DialogQueue<String>()
        queue.enqueue("first")
        queue.enqueue("second")
        queue.enqueue("third")

        assertEquals("first", queue.current)
        assertEquals(3, queue.size)

        assertEquals("second", queue.dismissCurrent())
        assertEquals(2, queue.size)
        assertEquals("third", queue.dismissCurrent())
        assertNull(queue.dismissCurrent())
        assertTrue(queue.isEmpty)
    }

    @Test
    fun removeAndClearUpdateQueueState() {
        val queue = H2CO3DialogQueue<String>()
        queue.enqueue("a")
        queue.enqueue("b")
        assertTrue(queue.remove("a"))
        assertEquals("b", queue.current)
        queue.clear()
        assertTrue(queue.isEmpty)
        assertNull(queue.current)
    }
}

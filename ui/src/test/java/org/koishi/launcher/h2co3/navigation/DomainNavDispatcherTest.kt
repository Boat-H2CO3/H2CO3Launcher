package org.koishi.launcher.h2co3.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainNavDispatcherTest {

    @Test
    fun actionsBeforeReadyAreQueuedAndFlushedInFifoOrder() {
        val gate = DomainNavDispatcher()
        val log = mutableListOf<String>()

        gate.dispatch { log.add("first") }
        gate.dispatch { log.add("second") }
        assertEquals(2, gate.pendingCount)
        assertTrue(log.isEmpty())

        gate.markReady()
        assertEquals(listOf("first", "second"), log)
        assertEquals(0, gate.pendingCount)
        assertTrue(gate.isReady)

        gate.dispatch { log.add("third") }
        assertEquals(listOf("first", "second", "third"), log)
    }

    @Test
    fun markNotReadyQueuesAgainAndPreservesAcrossNotReadyPeriods() {
        val gate = DomainNavDispatcher()
        val log = mutableListOf<Int>()
        gate.dispatch { log.add(0) }
        gate.markReady()
        assertEquals(listOf(0), log)

        gate.markNotReady()
        assertFalse(gate.isReady)
        gate.dispatch { log.add(1) }
        gate.dispatch { log.add(2) }
        assertEquals(listOf(0), log)
        gate.markReady()
        assertEquals(listOf(0, 1, 2), log)
    }

    @Test
    fun clearPendingDropsQueuedActionsWithoutExecuting() {
        val gate = DomainNavDispatcher()
        var ran = 0
        gate.dispatch { ran++ }
        gate.clearPending()
        gate.markReady()
        assertEquals(0, ran)
    }
}

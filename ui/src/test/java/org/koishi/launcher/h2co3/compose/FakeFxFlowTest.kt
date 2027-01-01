package org.koishi.launcher.h2co3.compose

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.koishi.launcher.h2co3core.fakefx.beans.property.SimpleObjectProperty

@OptIn(ExperimentalCoroutinesApi::class)
class FakeFxFlowTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun asFlowEmitsInitialValueThenDistinctUpdates() = runTest(dispatcher) {
        val prop = SimpleObjectProperty("a")
        val received = mutableListOf<String?>()

        val job = launch {
            prop.asFlow().collect { received.add(it) }
        }
        advanceUntilIdle()

        prop.value = "b"
        advanceUntilIdle()
        prop.value = "b"
        advanceUntilIdle()
        prop.value = "c"
        advanceUntilIdle()
        prop.value = "d"
        advanceUntilIdle()

        assertEquals(listOf("a", "b", "c", "d"), received)
        job.cancel()
        advanceUntilIdle()
    }

    @Test
    fun asFlowRemovesListenerWhenCollectorCancels() = runTest(dispatcher) {
        val prop = SimpleObjectProperty("start")
        val received = mutableListOf<String?>()

        val job = launch {
            prop.asFlow().collect { received.add(it) }
        }
        advanceUntilIdle()
        job.cancel()
        advanceUntilIdle()

        // After cancellation the property can still be set safely without notifying a dead collector.
        prop.value = "after-cancel"
        advanceUntilIdle()
        assertEquals("after-cancel", prop.value)
        assertEquals(listOf("start"), received)
    }

    @Test
    fun asFlowSurvivesBurstMutationsAndNeverDropsLatestValue() = runTest(dispatcher) {
        val prop = SimpleObjectProperty(0)
        val received = mutableListOf<Int?>()

        val job = launch {
            prop.asFlow().collect { received.add(it) }
        }
        advanceUntilIdle()

        // Burst 150 synchronous writes (more than the default 64 channel buffer).
        for (i in 1..150) {
            prop.value = i
        }
        advanceUntilIdle()

        assertEquals(0, received.first())
        assertEquals(150, received.last())
        job.cancel()
        advanceUntilIdle()
    }
}

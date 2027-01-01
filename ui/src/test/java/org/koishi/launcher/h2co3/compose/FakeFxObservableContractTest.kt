package org.koishi.launcher.h2co3.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3core.fakefx.beans.property.SimpleBooleanProperty
import org.koishi.launcher.h2co3core.fakefx.beans.property.SimpleObjectProperty
import org.koishi.launcher.h2co3core.fakefx.beans.value.ChangeListener

/**
 * Characterization tests locking down fakefx ObservableValue contracts that
 * Compose bridges depend on. These run on plain JVM without Android framework.
 */
class FakeFxObservableContractTest {

    @Test
    fun changeListenerReceivesOldAndNewValues() {
        val prop = SimpleObjectProperty("a")
        val events = mutableListOf<Pair<String?, String?>>()
        val listener = ChangeListener<String> { _, oldV, newV -> events.add(oldV to newV) }
        prop.addListener(listener)

        prop.value = "b"
        assertEquals(listOf("a" to "b"), events)
    }

    @Test
    fun changeListenerFiltersEqualsEqualValuesEvenWhenDifferentInstance() {
        val prop = SimpleObjectProperty(String(charArrayOf('h', 'i')))
        val changes = mutableListOf<String?>()
        prop.addListener(ChangeListener<String> { _, _, newV -> changes.add(newV) })

        // Different reference but equal content: SingleChange filters via equals().
        prop.value = String(charArrayOf('h', 'i'))
        assertTrue(changes.isEmpty())

        prop.value = String(charArrayOf('h', 'o'))
        assertEquals(listOf("ho"), changes)
    }

    @Test
    fun changeListenerReceivesConsecutiveChangesWithoutManualRead() {
        val prop = SimpleObjectProperty("0")
        val changes = mutableListOf<String?>()
        prop.addListener(ChangeListener<String> { _, _, newV -> changes.add(newV) })

        // SingleChange reads observable.getValue() internally, resetting validity.
        prop.value = "1"
        prop.value = "2"
        assertEquals(listOf("1", "2"), changes)
    }

    @Test
    fun invalidationListenerWithoutReadingValueStopsAfterFirstEvent() {
        val prop = SimpleObjectProperty("0")
        var count = 0
        val listener = InvalidationListener { count++ }
        prop.addListener(listener)

        // Documented fakefx lazy-invalidation semantics: markInvalid only fires while valid == true,
        // and only get()/getValue() resets validity.
        prop.value = "1"
        prop.value = "2"
        assertEquals(1, count)

        // Reading value resets validity so the next mutation notifies again.
        prop.value
        prop.value = "3"
        assertEquals(2, count)
    }

    @Test
    fun invalidationListenerReadingValueInCallbackReceivesAllChanges() {
        val prop = SimpleObjectProperty("0")
        val observed = mutableListOf<String?>()
        val listener = InvalidationListener { source ->
            // Same pattern used by FakeFxCompose.observeAsState(): read value to revalidate.
            observed.add(prop.value)
        }
        prop.addListener(listener)

        prop.value = "1"
        prop.value = "2"
        prop.value = "3"
        assertEquals(listOf("1", "2", "3"), observed)
    }

    @Test
    fun removeChangeListenerStopsNotifications() {
        val prop = SimpleObjectProperty(1)
        val changes = mutableListOf<Int?>()
        val listener = ChangeListener<Int> { _, _, newV -> changes.add(newV) }
        prop.addListener(listener)

        prop.value = 2
        prop.removeListener(listener)
        prop.value = 3
        assertEquals(listOf(2), changes)
    }

    @Test
    fun removeInvalidationListenerStopsNotifications() {
        val prop = SimpleObjectProperty(1)
        var count = 0
        val listener = InvalidationListener { count++ }
        prop.addListener(listener)

        prop.value = 2
        assertEquals(1, count)
        prop.removeListener(listener)
        prop.value = 3
        assertEquals(1, count)
    }

    @Test
    fun mappedObservableValueTracksSourceUpdates() {
        val source = SimpleObjectProperty("ab")
        val mapped = source.map { it.length }
        val changes = mutableListOf<Int?>()
        mapped.addListener(ChangeListener<Int> { _, _, newV -> changes.add(newV) })

        assertEquals(2, mapped.value)
        source.value = "abcd"
        assertEquals(4, mapped.value)
        assertEquals(listOf(4), changes)
    }

    @Test
    fun booleanPropertyChangesNotifyListeners() {
        val prop = SimpleBooleanProperty(false)
        val values = mutableListOf<Boolean>()
        prop.addListener(ChangeListener<Boolean> { _, _, newV -> values.add(newV ?: false) })

        prop.value = true
        prop.value = true
        prop.value = false
        assertEquals(listOf(true, false), values)
    }
}

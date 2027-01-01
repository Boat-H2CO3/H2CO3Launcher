package org.koishi.launcher.h2co3.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePayloadRegistryTest {

    @Test
    fun putGeneratesUniqueKeysAndTypedLookupWorks() {
        val registry = RoutePayloadRegistry()
        val k1 = registry.put("hello")
        val k2 = registry.put(123)

        assertTrue(k1 != k2)
        assertEquals("hello", registry.getAs(k1, String::class.java))
        assertEquals(123, registry.getAs(k2, Int::class.javaObjectType))
        assertNull(registry.getAs(k1, Int::class.javaObjectType))
        assertEquals(2, registry.size())
    }

    @Test
    fun releaseIsAtomicAndDisposesOnlyOnce() {
        val registry = RoutePayloadRegistry()
        var disposeCount = 0
        val key = registry.put("payload", onDispose = { disposeCount++ })

        assertTrue(registry.release(key))
        assertFalse(registry.release(key))
        assertEquals(1, disposeCount)
        assertEquals(0, registry.size())
        assertNull(registry.get(key))
    }

    @Test
    fun clearReleasesAllPendingEntries() {
        val registry = RoutePayloadRegistry()
        var disposeCount = 0
        repeat(5) {
            registry.put("item$it", onDispose = { disposeCount++ })
        }
        assertEquals(5, registry.size())

        registry.clear()
        assertEquals(5, disposeCount)
        assertEquals(0, registry.size())

        // Second clear is a no-op.
        registry.clear()
        assertEquals(5, disposeCount)
    }
}

package org.koishi.launcher.h2co3.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManageRouteIndexTest {

    @Test
    fun fiveDistinctGraphsAndRootsMapByIndex() {
        val graphs = (0 until 5).map { ManageRouteIndex.graphForIndex(it) }
        val roots = (0 until 5).map { ManageRouteIndex.rootForIndex(it) }
        assertEquals(5, graphs.toSet().size)
        assertEquals(5, roots.toSet().size)
        for (i in 0 until 5) {
            val rootName = roots[i]::class.qualifiedName
            assertEquals(i, ManageRouteIndex.subTabIndexForRootRoute(rootName))
            assertTrue(ManageRouteIndex.isRootRoute(rootName))
            assertFalse(ManageRouteIndex.isTempRoute(rootName))
        }
    }

    @Test
    fun tempRoutesAreRecognizedAndNeverMatchRoots() {
        assertEquals(9, ManageRouteIndex.tempRouteNames.size)
        assertEquals(5, ManageRouteIndex.rootRouteNames.size)
        val sampleTemp = ManageTempRoute.ModpackInstall("key-123")::class.qualifiedName
        assertTrue(ManageRouteIndex.isTempRoute(sampleTemp))
        assertFalse(ManageRouteIndex.isRootRoute(sampleTemp))
        assertNull(ManageRouteIndex.subTabIndexForRootRoute(sampleTemp))
        assertFalse(ManageRouteIndex.isTempRoute(null))
        assertFalse(ManageRouteIndex.isRootRoute(null))
    }

    @Test
    fun legacyPageIdsMapToExpectedSubTabsAndGroupsAreUnique() {
        assertEquals(0, ManageRouteIndex.indexForLegacyPageId(15000))
        assertEquals(1, ManageRouteIndex.indexForLegacyPageId(15001))
        assertEquals(2, ManageRouteIndex.indexForLegacyPageId(15002))
        assertEquals(3, ManageRouteIndex.indexForLegacyPageId(15003))
        assertEquals(4, ManageRouteIndex.indexForLegacyPageId(15004))
        assertNull(ManageRouteIndex.indexForLegacyPageId(99999))
        assertEquals(5, ManageRouteIndex.allGroups().toSet().size)
    }
}

package org.koishi.launcher.h2co3.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koishi.launcher.h2co3.ui.download.DownloadKind

class DownloadRouteIndexTest {

    @Test
    fun sixDistinctGraphsAndRootsMapByIndex() {
        val graphs = (0 until 6).map { DownloadRouteIndex.graphForIndex(it) }
        val roots = (0 until 6).map { DownloadRouteIndex.rootForIndex(it) }
        assertEquals(6, graphs.toSet().size)
        assertEquals(6, roots.toSet().size)
        for (i in 0 until 6) {
            val rootName = roots[i]::class.qualifiedName
            assertEquals(i, DownloadRouteIndex.subTabIndexForRootRoute(rootName))
            assertTrue(DownloadRouteIndex.isRootRoute(rootName))
            assertFalse(DownloadRouteIndex.isTempRoute(rootName))
        }
    }

    @Test
    fun downloadKindMappingMatchesLegacyContract() {
        assertEquals(DownloadKind.MODPACK, DownloadRouteIndex.downloadKindForTab(1))
        assertEquals(DownloadKind.MOD, DownloadRouteIndex.downloadKindForTab(2))
        assertEquals(DownloadKind.RESOURCE_PACK, DownloadRouteIndex.downloadKindForTab(3))
        assertEquals(DownloadKind.WORLD, DownloadRouteIndex.downloadKindForTab(4))
        assertEquals(DownloadKind.SHADER_PACK, DownloadRouteIndex.downloadKindForTab(5))
        assertEquals(DownloadKind.SHADER_PACK, DownloadRouteIndex.downloadKindForTab(0))
    }

    @Test
    fun sevenTempRoutesRecognizedAndGroupsUnique() {
        assertEquals(7, DownloadRouteIndex.tempRouteNames.size)
        assertEquals(6, DownloadRouteIndex.rootRouteNames.size)
        val sample = DownloadTempRoute.ModVersion("abc")::class.qualifiedName
        assertTrue(DownloadRouteIndex.isTempRoute(sample))
        assertNull(DownloadRouteIndex.subTabIndexForRootRoute(sample))
        assertEquals(6, DownloadRouteIndex.allGroups().toSet().size)
        assertNull(DownloadRouteIndex.subTabIndexForRootRoute(null))
    }
}

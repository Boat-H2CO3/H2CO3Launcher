package com.mio.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VulkanDependencyTest {

    @Test
    fun normalizesSnapshotPreRc() {
        assertEquals("26.3", normalizeMcVersion("26.3-snapshot-3"))
        assertEquals("1.21", normalizeMcVersion("1.21-pre-1"))
        assertEquals("1.21", normalizeMcVersion("1.21-rc-1"))
        assertEquals("1.21.4", normalizeMcVersion("1.21.4"))
        assertEquals("25w14a", normalizeMcVersion("25w14a"))
    }

    @Test
    fun singleVersionMatchesNormalizedItself() {
        val span = McSingleVersion("26.2")
        assertTrue("26.2" in span)
        assertTrue("26.2-snapshot-1" in span)
        assertFalse("26.3" in span)
        assertEquals("26.3", span.exclusiveEnd)
    }

    @Test
    fun rangeIsInclusiveOnBothEnds() {
        val span = McVersionRange("26.2", "26.3")
        assertTrue("26.2" in span)
        assertTrue("26.3" in span)
        assertTrue("26.3-snapshot-2" in span)
        assertFalse("26.1" in span)
        assertFalse("26.4" in span)
        assertEquals("26.4", span.exclusiveEnd)
    }

    @Test
    fun onwardHasNoUpperBound() {
        val span = McVersionOnward("26.2")
        assertTrue("26.2" in span)
        assertTrue("26.4" in span)
        assertFalse("26.1" in span)
        assertNull(span.exclusiveEnd)
    }

    @Test
    fun dependencyLevelPrioritizesRequired() {
        val dep = VulkanDependency(
            "feat",
            requiredIn = listOf(McVersionOnward("26.3")),
            optionalIn = listOf(McVersionRange("26.2", "26.3")),
            unusedIn = listOf(McSingleVersion("26.1"))
        )
        assertEquals(VulkanDependencyLevel.REQUIRED, dep.levelAt("26.3"))
        assertEquals(VulkanDependencyLevel.OPTIONAL, dep.levelAt("26.2"))
        assertEquals(VulkanDependencyLevel.UNUSED, dep.levelAt("26.1"))
        assertEquals(VulkanDependencyLevel.UNUSED, dep.levelAt("1.21.4"))
    }

    @Test
    fun profileVersionsStartAtMinAndAreSorted() {
        val versions = VulkanRequirements.PROFILE_VERSIONS
        assertEquals(VulkanRequirements.MIN_MC_VERSION, versions.first())
        val sorted = versions.sortedWith { a, b ->
            org.koishi.launcher.h2co3core.util.versioning.GameVersionNumber.compare(a, b)
        }
        assertEquals(sorted, versions)
    }

    private fun fullCapabilities() = VulkanCapabilities(
        apiVersionMajor = 1, apiVersionMinor = 3, apiVersionPatch = 2,
        extensions = VulkanRequirements.EXTENSIONS.map { it.name },
        features = VulkanRequirements.FEATURES.associate { it.name to true }
    )

    @Test
    fun belowVulkan12IsUnsupportedEverywhere() {
        val caps = VulkanCapabilities(1, 1, 0, emptyList(), emptyMap())
        val profiles = caps.profileSupport()
        assertEquals(1, profiles.size)
        assertFalse(profiles.single().supported)
        assertNull(profiles.single().until)
    }

    @Test
    fun fullyCapableDeviceSupportsAllProfiles() {
        val profiles = fullCapabilities().profileSupport()
        assertTrue(profiles.isNotEmpty())
        assertTrue(profiles.all { it.supported })
        // 相邻同支持态区间被合并为单个无上界范围
        assertEquals(1, profiles.size)
        assertNull(profiles.single().until)
    }

    @Test
    fun missingRequiredExtensionBlocksSupport() {
        val caps = fullCapabilities().let {
            it.copy(extensions = it.extensions - "VK_KHR_synchronization2")
        }
        val support = caps.supportFor("26.2")
        assertFalse(support.isSupported)
        assertTrue(support.missingRequired.any { it.dependency.name == "VK_KHR_synchronization2" })
    }

    @Test
    fun fullDeviceHasNoMissingRequired() {
        val support = fullCapabilities().supportFor("26.2")
        assertTrue(support.isSupported)
        assertTrue(support.missingRequired.isEmpty())
    }
}
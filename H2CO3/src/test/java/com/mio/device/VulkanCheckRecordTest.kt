package com.mio.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koishi.launcher.h2co3core.util.gson.JsonUtils

class VulkanCheckRecordTest {

    private fun sampleRecord() = VulkanCheckRecord(
        useCustomDriver = true,
        driverPath = "/data/app/driver/lib",
        driverLib = "libvulkan_freedreno.so",
        driverGpu = "adreno",
        apiVersion = "1.3.2",
        needsDivisorShim = true,
        needsFillModeEmulation = false,
        supportedRanges = listOf(
            VulkanCheckRecord.Range("26.2", "26.3"),
            VulkanCheckRecord.Range("26.4", null)
        ),
        version = VulkanRequirements.VULKAN_REQUIREMENTS_VERSION
    )

    @Test
    fun gsonRoundTripPreservesAllFields() {
        val record = sampleRecord()
        val json = JsonUtils.GSON.toJson(record)
        val restored = JsonUtils.GSON.fromJson(json, VulkanCheckRecord::class.java)
        assertEquals(record, restored)
    }

    @Test
    fun emptyJsonDecodesToDefaults() {
        val restored = JsonUtils.GSON.fromJson("{}", VulkanCheckRecord::class.java)
        assertEquals(VulkanCheckRecord(), restored)
        assertFalse(restored.useCustomDriver)
        assertEquals(0, restored.version)
        assertTrue(restored.supportedRanges.isEmpty())
    }

    @Test
    fun legacyJsonWithoutUseCustomDriverDefaultsFalse() {
        // useTurnip 改名前的旧记录缺 useCustomDriver 字段，按系统驱动状态解码
        val json = """{"driverPath":"","apiVersion":"1.2.0","version":0}"""
        val restored = JsonUtils.GSON.fromJson(json, VulkanCheckRecord::class.java)
        assertFalse(restored.useCustomDriver)
        assertEquals("1.2.0", restored.apiVersion)
    }

    @Test
    fun isSupportedRespectsInclusiveSinceExclusiveUntil() {
        val record = sampleRecord()
        assertTrue(record.isSupported("26.2"))
        assertFalse(record.isSupported("26.3")) // until 排他，也是两段之间的空隙
        assertTrue(record.isSupported("26.4"))
        assertTrue(record.isSupported("26.4.1")) // 第二段无上界
        assertFalse(record.isSupported("26.1"))
    }

    @Test
    fun isSupportedNormalizesPrereleaseVersions() {
        val record = sampleRecord()
        // FCL 契约：isSupported 接收已归一化版本，归一化由调用方（ensureSupported）经 normalizeMcVersion 完成
        assertTrue(record.isSupported(normalizeMcVersion("26.2-snapshot-1")))
        assertFalse(record.isSupported(normalizeMcVersion("26.1-pre-1")))
        // 原始 snapshot 串在版本表中排序先于正式版 26.2，不经归一化直接比较判为不支持
        assertFalse(record.isSupported("26.2-snapshot-1"))
    }

    @Test
    fun emptyRangesSupportNothing() {
        assertFalse(VulkanCheckRecord().isSupported("26.2"))
    }
}
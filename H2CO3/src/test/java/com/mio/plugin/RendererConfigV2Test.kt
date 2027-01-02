package com.mio.plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RendererConfigV2Test {

    @Test
    fun parsesFullConfigWithAllEnvTypes() {
        val json = """
            {
              "displayName": "TestRenderer",
              "rendererId": "test-renderer",
              "rendererGLPath": "**|libGL.so",
              "rendererEGLPath": "**|libEGL.so",
              "dlopenLibPaths": ["**|libextra.so"],
              "minMCVer": "1.20",
              "maxMCVer": "1.21.4",
              "env": [
                {"type": "NormalEnv", "key": "FIXED", "value": "1"},
                {"type": "SelectableEnv", "key": "MODE", "check": true,
                 "items": {"defaultValue": "a", "values": ["b", "c"]}},
                {"type": "CustomizableEnv", "key": "CUSTOM", "defaultValue": "def"},
                {"type": "ToggleableEnv", "key": "FLAG", "value": "1", "toggle": false}
              ]
            }
        """.trimIndent()
        val config = rendererV2Json.decodeFromString<RendererConfigV2>(json)
        assertEquals("TestRenderer", config.displayName)
        assertEquals("test-renderer", config.rendererId)
        assertEquals("**|libGL.so", config.rendererGLPath)
        assertEquals(listOf("**|libextra.so"), config.dlopenLibPaths)
        assertEquals("1.20", config.minMCVer)
        assertEquals("1.21.4", config.maxMCVer)
        assertEquals(4, config.env.size)
        assertTrue(config.env[0] is NormalEnvV2)
        assertTrue(config.env[1] is SelectableEnvV2)
        assertTrue(config.env[2] is CustomizableEnvV2)
        assertTrue(config.env[3] is ToggleableEnvV2)

        val selectable = config.env[1] as SelectableEnvV2
        assertEquals("a", selectable.items.defaultValue)
        assertEquals(listOf("b", "c"), selectable.items.values)
        assertEquals(true, selectable.check)

        val toggle = config.env[3] as ToggleableEnvV2
        assertEquals(false, toggle.toggle)
        assertEquals("1", toggle.value)
    }

    @Test
    fun toleratesUnknownFields() {
        val json = """
            {
              "displayName": "X",
              "rendererId": "x",
              "rendererGLPath": "libGL.so",
              "rendererEGLPath": "libEGL.so",
              "someFutureField": {"nested": 1},
              "env": [{"type": "NormalEnv", "key": "K", "value": "V", "extra": true}]
            }
        """.trimIndent()
        val config = rendererV2Json.decodeFromString<RendererConfigV2>(json)
        assertEquals("X", config.displayName)
        assertEquals(1, config.env.size)
        assertEquals("V", (config.env[0] as NormalEnvV2).value)
    }

    @Test
    fun defaultsAreEmptyAndNull() {
        val json = """
            {
              "displayName": "Minimal",
              "rendererId": "minimal",
              "rendererGLPath": "libGL.so",
              "rendererEGLPath": "libEGL.so"
            }
        """.trimIndent()
        val config = rendererV2Json.decodeFromString<RendererConfigV2>(json)
        assertTrue(config.dlopenLibPaths.isEmpty())
        assertTrue(config.env.isEmpty())
        assertNull(config.minMCVer)
        assertNull(config.maxMCVer)
    }

    @Test
    fun selectableCheckNullMeansAlwaysEnabled() {
        val json = """
            {
              "displayName": "X", "rendererId": "x",
              "rendererGLPath": "g", "rendererEGLPath": "e",
              "env": [{"type": "SelectableEnv", "key": "K", "check": null,
                       "items": {"defaultValue": "v"}}]
            }
        """.trimIndent()
        val config = rendererV2Json.decodeFromString<RendererConfigV2>(json)
        assertNull((config.env[0] as SelectableEnvV2).check)
    }
}
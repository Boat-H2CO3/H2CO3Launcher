package com.mio.plugin

import com.mio.data.Renderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RendererPluginParseTest {

    @Test
    fun parsesV1RendererMeta() {
        val r = parseV1RendererSpec(
            "TestGL:libGL.so:libEGL.so", "a renderer", "BOAT_A:BOAT_B", "POJAV_A:POJAV_B",
            "/data/app/pkg/lib", "com.example.plugin", "Plugin Label", "1.20", "1.21.4"
        )!!
        assertEquals("TestGL", r.name)
        assertEquals("a renderer", r.des)
        assertEquals("libGL.so", r.glName)
        assertEquals("libEGL.so", r.eglName)
        assertEquals("/data/app/pkg/lib", r.path)
        assertEquals(listOf("BOAT_A", "BOAT_B"), r.boatEnv)
        assertEquals(listOf("POJAV_A", "POJAV_B"), r.pojavEnv)
        assertEquals("com.example.plugin", r.id)
        assertEquals("1.20", r.minMCver)
        assertEquals("1.21.4", r.maxMCver)
        assertEquals("Plugin Label", r.source)
        assertEquals("", r.pojavRendererId)
    }

    @Test
    fun v1RendererStringWithTooFewSegmentsIsRejected() {
        assertNull(parseV1RendererSpec("Only:Two", "d", "", "", "/dir", "pkg", "L", "", ""))
        assertNull(parseV1RendererSpec("Single", "d", "", "", "/dir", "pkg", "L", "", ""))
    }

    @Test
    fun parsesLegacyH2co3RendererMeta() {
        val r = parseLegacyRendererSpec(
            "LegacyGL:libGL.so:libEGL.so", "legacy renderer", "H2_A:H2_B", "POJAV_A:POJAV_B",
            "/data/app/legacy/lib", "com.example.legacy", "Legacy Label"
        )!!
        assertEquals("LegacyGL", r.name)
        assertEquals("libGL.so", r.glName)
        assertEquals("/data/app/legacy/lib", r.path)
        // H2CO3 旧 meta 的 h2co3Env 落到 boatEnv 语义
        assertEquals(listOf("H2_A", "H2_B"), r.boatEnv)
        assertEquals(listOf("POJAV_A", "POJAV_B"), r.pojavEnv)
        assertEquals("com.example.legacy", r.id)
        assertEquals("Legacy Label", r.source)
        // 旧插件无版本声明
        assertEquals("", r.minMCver)
        assertEquals("", r.maxMCver)
    }

    @Test
    fun legacyRendererStringWithTooFewSegmentsIsRejected() {
        assertNull(parseLegacyRendererSpec("Bad:String", "d", "", "", "/dir", "pkg", "L"))
    }

    @Test
    fun resolveLibValueKeepsFileNameForDirJoiningKeys() {
        assertEquals("libx.so", resolveLibValue("DLOPEN", "**|libx.so", "/dir"))
        assertEquals("libx.so", resolveLibValue("LIB_MESA_NAME", "**|libx.so", "/dir"))
        assertEquals("libx.so", resolveLibValue("MESA_LIBRARY", "/abs/libx.so", "/dir"))
    }

    @Test
    fun resolveLibValueExpandsAbsolutePathForOtherKeys() {
        assertEquals("/dir/libx.so", resolveLibValue("OTHER", "**|libx.so", "/dir"))
        assertEquals("plain", resolveLibValue("OTHER", "plain", "/dir"))
    }

    @Test
    fun toV1LibPathConvertsNativePrefix() {
        assertEquals("/libx.so", toV1LibPath("**|libx.so"))
        assertEquals("libx.so", toV1LibPath("libx.so"))
    }

    private fun config(
        env: List<EnvV2> = emptyList(),
        dlopenLibPaths: List<String> = emptyList()
    ) = RendererConfigV2(
        displayName = "X", rendererId = "x",
        rendererGLPath = "**|libGL.so", rendererEGLPath = "**|libEGL.so",
        dlopenLibPaths = dlopenLibPaths, env = env
    )

    @Test
    fun buildPojavEnvDefaultsAndDlopenMerge() {
        val cfg = config(
            env = listOf(
                NormalEnvV2("FIXED", "1"),
                NormalEnvV2("DLOPEN", "**|liba.so"),
                SelectableEnvV2("MODE", items = EnvItemsV2("a", listOf("b")), check = true),
                ToggleableEnvV2("FLAG", "1", toggle = false),
                CustomizableEnvV2("CUSTOM", defaultValue = null)
            ),
            dlopenLibPaths = listOf("**|libb.so", "**|liba.so")
        )
        val env = buildPojavEnv(cfg, "/dir", emptyMap())
        assertTrue(env.contains("FIXED=1"))
        assertTrue(env.contains("MODE=a"))
        // toggle 默认关闭、customizable 默认空 → 不出现
        assertTrue(env.none { it.startsWith("FLAG=") })
        assertTrue(env.none { it.startsWith("CUSTOM=") })
        // DLOPEN 合并去重（env 内 liba + dlopenLibPaths libb/liba）
        assertTrue(env.contains("DLOPEN=liba.so,libb.so"))
    }

    @Test
    fun buildPojavEnvAppliesUserPrefs() {
        val cfg = config(
            env = listOf(
                SelectableEnvV2("MODE", items = EnvItemsV2("a"), check = true),
                ToggleableEnvV2("FLAG", "1", toggle = false),
                CustomizableEnvV2("CUSTOM", defaultValue = null)
            )
        )
        val prefs = mapOf(
            "MODE@enabled" to "false",
            "FLAG@enabled" to "true",
            "CUSTOM" to "xyz"
        )
        val env = buildPojavEnv(cfg, "/dir", prefs)
        assertTrue(env.none { it.startsWith("MODE=") })
        assertTrue(env.contains("FLAG=1"))
        assertTrue(env.contains("CUSTOM=xyz"))
    }

    private fun spec(
        values: List<String>,
        defaultOrder: List<String> = values,
        inheritFrom: String? = null,
        nativeValue: String? = null
    ) = RendererPlugin.OrderedSpec(
        options = values.map { RendererPlugin.OrderedOption(it, it) },
        defaultOrder = defaultOrder,
        inheritFrom = inheritFrom,
        nativeValue = nativeValue
    )

    @Test
    fun coerceOrderDropsUnknownDedupsAndAppendsMissing() {
        val s = spec(listOf("a", "b", "c"))
        assertEquals("b,a,c", coerceOrder("b,a", s))
        assertEquals("b,a,c", coerceOrder("b,x,a,b", s))
        assertEquals("a,b,c", coerceOrder(null, s))
    }

    @Test
    fun expandOrderReplacesNativePseudoItem() {
        val child = spec(
            values = listOf("multiarrays", "multiindirect", "unroll"),
            inheritFrom = "multidrawOrder",
            nativeValue = "multiarrays"
        )
        // 父序 native→multiarrays，compute 不在候选被剔除，缺 multiindirect 补尾
        assertEquals("multiarrays,unroll,multiindirect", expandOrder("native,unroll,compute", child))
    }

    @Test
    fun multidrawOrderTablesAreSelfConsistent() {
        // 每个条目的默认序恰好覆盖其候选集合（OrderedSpec 构造约束的同源检查）
        MG_MULTIDRAW_ORDERS.forEach { (key, order) ->
            assertEquals(key, order.size, order.toSet().size)
        }
        // 异常条目的 nativeValue 必在其候选集合内
        MG_MULTIDRAW_NATIVES.forEach { (key, native) ->
            assertTrue(MG_MULTIDRAW_ORDERS.getValue(key).contains(native))
        }
    }
}
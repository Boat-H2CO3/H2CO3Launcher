package com.mio.manager

import com.mio.data.Renderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LegacyRendererMappingTest {

    @Test
    fun ordinalMappingMatchesLegacyEnumOrder() {
        assertEquals(Renderer.ID_GL4ES, LegacyRendererMapping.idForOrdinal(0))
        assertEquals(Renderer.ID_VIRGL, LegacyRendererMapping.idForOrdinal(1))
        assertEquals(Renderer.ID_VGPU, LegacyRendererMapping.idForOrdinal(2))
        assertEquals(Renderer.ID_ZINK, LegacyRendererMapping.idForOrdinal(3))
        assertEquals(Renderer.ID_FREEDRENO, LegacyRendererMapping.idForOrdinal(4))
        // GL4ES+ 映射到独立内置项（libgl4es_plus.so），不与 NGGL4ES 混用
        assertEquals(Renderer.ID_GL4ESPLUS, LegacyRendererMapping.idForOrdinal(5))
        // 自定义渲染器无内置对应
        assertNull(LegacyRendererMapping.idForOrdinal(6))
        assertEquals(Renderer.ID_MOBILEGLUES, LegacyRendererMapping.idForOrdinal(7))
    }

    @Test
    fun outOfRangeOrdinalReturnsNull() {
        assertNull(LegacyRendererMapping.idForOrdinal(-1))
        assertNull(LegacyRendererMapping.idForOrdinal(8))
        assertNull(LegacyRendererMapping.idForOrdinal(100))
    }

    @Test
    fun nameMappingAgreesWithOrdinal() {
        val names = listOf(
            "RENDERER_GL4ES", "RENDERER_VIRGL", "RENDERER_VGPU", "RENDERER_ZINK",
            "RENDERER_FREEDRENO", "RENDERER_GL4ESPLUS", "RENDERER_CUSTOM", "RENDERER_MOBILEGLUES"
        )
        names.forEachIndexed { ordinal, name ->
            assertEquals(
                "ordinal $ordinal / $name",
                LegacyRendererMapping.idForOrdinal(ordinal),
                LegacyRendererMapping.idForLegacyName(name)
            )
        }
    }

    @Test
    fun unknownNameReturnsNull() {
        assertNull(LegacyRendererMapping.idForLegacyName("RENDERER_UNKNOWN"))
        assertNull(LegacyRendererMapping.idForLegacyName(""))
    }

    @Test
    fun deviceCurrentRendererZeroMapsToHolyGl4es() {
        // 设备当前 config.json renderer=0 即 Holy-GL4ES，迁移后不能丢
        assertEquals(Renderer.ID_GL4ES, LegacyRendererMapping.idForOrdinal(0))
    }
}
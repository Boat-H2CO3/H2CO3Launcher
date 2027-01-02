package com.mio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koishi.launcher.h2co3core.util.versioning.GameVersionNumber

class RendererTest {

    private fun renderer(
        id: String = Renderer.ID_GL4ES,
        path: String = "",
        glName: String = "libgl4es_114.so",
        eglName: String = "libEGL.so",
        minMCver: String = "",
        maxMCver: String = ""
    ) = Renderer(
        name = "Holy-GL4ES",
        des = "desc",
        glName = glName,
        eglName = eglName,
        path = path,
        boatEnv = null,
        pojavEnv = null,
        id = id,
        minMCver = minMCver,
        maxMCver = maxMCver
    )

    @Test
    fun glAndEglPathWithoutDir() {
        val r = renderer()
        assertEquals("libgl4es_114.so", r.getGLPath())
        assertEquals("libEGL.so", r.getEGLPath())
    }

    @Test
    fun glAndEglPathWithDir() {
        val r = renderer(path = "/data/app/plugin/lib")
        assertEquals("/data/app/plugin/lib/libgl4es_114.so", r.getGLPath())
        assertEquals("/data/app/plugin/lib/libEGL.so", r.getEGLPath())
    }

    @Test
    fun equalityIsByIdOnly() {
        val a = renderer(id = Renderer.ID_ZINK, glName = "libA.so")
        val b = renderer(id = Renderer.ID_ZINK, glName = "libB.so")
        val c = renderer(id = Renderer.ID_GL4ES)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, c)
        assertTrue(a.isEqual(Renderer.ID_ZINK))
        assertFalse(a.isEqual(Renderer.ID_GL4ES))
    }

    @Test
    fun builtinIdsAreDistinct() {
        val ids = listOf(
            Renderer.ID_GL4ES, Renderer.ID_VIRGL, Renderer.ID_VGPU, Renderer.ID_ZINK,
            Renderer.ID_FREEDRENO, Renderer.ID_NGGL4ES, Renderer.ID_MOBILEGLUES, Renderer.ID_SFPEW,
            Renderer.ID_GL4ESPLUS
        )
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { it.isNotEmpty() })
    }

    /** 版本门控规格：min/max 空串即无界，否则按 GameVersionNumber 比较（含边界） */
    private fun compatible(r: Renderer, mcVersion: String): Boolean {
        val lowerOk = r.minMCver.isEmpty() || GameVersionNumber.compare(mcVersion, r.minMCver) >= 0
        val upperOk = r.maxMCver.isEmpty() || GameVersionNumber.compare(mcVersion, r.maxMCver) <= 0
        return lowerOk && upperOk
    }

    @Test
    fun versionFilterRespectsUpperBound() {
        val gl4es = renderer(maxMCver = "1.21.4")
        assertTrue(compatible(gl4es, "1.20.1"))
        assertTrue(compatible(gl4es, "1.21.4"))
        assertFalse(compatible(gl4es, "1.21.5"))
    }

    @Test
    fun versionFilterNoBoundMeansAllVersions() {
        val mg = renderer(id = Renderer.ID_MOBILEGLUES)
        assertTrue(compatible(mg, "1.8.9"))
        assertTrue(compatible(mg, "1.21.4"))
    }

    @Test
    fun displayMaxFallsBackToMaxButGatingUsesMax() {
        val zink = renderer(id = Renderer.ID_ZINK, maxMCver = "26.3-snapshot-3").copy(displayMaxMCver = "26.2")
        // 展示上界回落
        assertEquals("26.2", zink.displayMaxMCver.ifEmpty { zink.maxMCver })
        // 兼容性判断始终用 maxMCver：26.2 在 max 之内
        assertTrue(compatible(zink, "26.2"))
    }
}
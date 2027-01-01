package org.koishi.launcher.h2co3.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koishi.launcher.h2co3.compose.color.ColorHexCodec

class ColorHexCodecTest {

    @Test
    fun hexRoundTripPreservesEightDigitArgb() {
        val sample = 0x80FF40C0.toInt()
        assertEquals("#80FF40C0", ColorHexCodec.toHex(sample))
        assertEquals(sample, ColorHexCodec.parseHexToArgb("#80FF40C0"))
        assertEquals(sample, ColorHexCodec.parseHexToArgb("80FF40C0"))
    }

    @Test
    fun legacyHexLengthsFollowOriginalBranchRules() {
        assertEquals(ColorHexCodec.argb(255, 0, 0, 0), ColorHexCodec.parseHexToArgb(""))
        // length <= 2 -> blue channel only
        assertEquals(ColorHexCodec.argb(255, 0, 0, 0xFF), ColorHexCodec.parseHexToArgb("FF"))
        // length == 6 -> RRGGBB with opaque alpha
        assertEquals(ColorHexCodec.argb(255, 0x12, 0x34, 0x56), ColorHexCodec.parseHexToArgb("#123456"))
        // length > 8 -> all channels -1 truncated to 0xFF bytes per channel
        assertEquals(0xFFFFFFFF.toInt(), ColorHexCodec.parseHexToArgb("123456789"))
    }

    @Test(expected = NumberFormatException::class)
    fun invalidHexThrowsNumberFormatException() {
        ColorHexCodec.parseHexToArgb("#ZZZZZZ")
    }

    @Test
    fun hsvConversionMatchesPrimaryColors() {
        val redArgb = ColorHexCodec.argb(255, 255, 0, 0)
        val hsvRed = ColorHexCodec.rgbToHsv(redArgb)
        assertEquals(0f, hsvRed[0], 0.5f)
        assertEquals(1f, hsvRed[1], 0.01f)
        assertEquals(1f, hsvRed[2], 0.01f)
        assertEquals(redArgb, ColorHexCodec.hsvToArgb(hsvRed[0], hsvRed[1], hsvRed[2], 255))
    }

    @Test
    fun hsvRoundTripPreservesArbitraryOpaqueColorWithinTolerance() {
        val argb = ColorHexCodec.argb(255, 33, 140, 210)
        val hsv = ColorHexCodec.rgbToHsv(argb)
        val restored = ColorHexCodec.hsvToArgb(hsv[0], hsv[1], hsv[2], 255)
        assertEquals(33, ColorHexCodec.red(restored))
        assertEquals(140, ColorHexCodec.green(restored))
        assertTrue(kotlin.math.abs(210 - ColorHexCodec.blue(restored)) <= 1)
    }
}

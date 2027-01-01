package org.koishi.launcher.h2co3.compose.color

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure Kotlin color hex & HSV helpers so color picker logic is unit-testable
 * on the JVM without android.graphics.Color.
 */
object ColorHexCodec {

    fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    fun alpha(argb: Int): Int = (argb shr 24) and 0xFF
    fun red(argb: Int): Int = (argb shr 16) and 0xFF
    fun green(argb: Int): Int = (argb shr 8) and 0xFF
    fun blue(argb: Int): Int = argb and 0xFF

    fun toHex(argb: Int): String = "#" + String.format(Locale.US, "%08X", argb)

    /**
     * Matches the legacy H2CO3LauncherColorPickerDialog hex branch behavior exactly.
     * Throws NumberFormatException for invalid hex digits.
     */
    fun parseHexToArgb(raw: String): Int {
        var colorString = raw
        if (colorString.startsWith("#")) {
            colorString = colorString.substring(1)
        }
        val a: Int
        val r: Int
        val g: Int
        val b: Int
        when (colorString.length) {
            0 -> {
                r = 0; a = 255; b = 0; g = 0
            }
            in 1..2 -> {
                a = 255; r = 0
                b = colorString.toInt(16)
                g = 0
            }
            3 -> {
                a = 255
                r = colorString.substring(0, 1).toInt(16)
                g = colorString.substring(1, 2).toInt(16)
                b = colorString.substring(2, 3).toInt(16)
            }
            4 -> {
                a = 255
                val parsedR = colorString.substring(0, 2).toInt(16)
                g = parsedR
                r = 0
                b = colorString.substring(2, 4).toInt(16)
            }
            5 -> {
                a = 255
                r = colorString.substring(0, 1).toInt(16)
                g = colorString.substring(1, 3).toInt(16)
                b = colorString.substring(3, 5).toInt(16)
            }
            6 -> {
                a = 255
                r = colorString.substring(0, 2).toInt(16)
                g = colorString.substring(2, 4).toInt(16)
                b = colorString.substring(4, 6).toInt(16)
            }
            7 -> {
                a = colorString.substring(0, 1).toInt(16)
                r = colorString.substring(1, 3).toInt(16)
                g = colorString.substring(3, 5).toInt(16)
                b = colorString.substring(5, 7).toInt(16)
            }
            8 -> {
                a = colorString.substring(0, 2).toInt(16)
                r = colorString.substring(2, 4).toInt(16)
                g = colorString.substring(4, 6).toInt(16)
                b = colorString.substring(6, 8).toInt(16)
            }
            else -> {
                a = -1; r = -1; g = -1; b = -1
            }
        }
        return argb(a, r, g, b)
    }

    /** Returns FloatArray [hueDeg (0..360), saturation (0..1), value (0..1)]. */
    fun rgbToHsv(argb: Int): FloatArray {
        val r = red(argb) / 255.0
        val g = green(argb) / 255.0
        val b = blue(argb) / 255.0
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val h: Double = when {
            delta == 0.0 -> 0.0
            max == r -> 60.0 * (((g - b) / delta) % 6.0)
            max == g -> 60.0 * (((b - r) / delta) + 2.0)
            else -> 60.0 * (((r - g) / delta) + 4.0)
        }
        val hueDeg = (if (h < 0) h + 360.0 else h).toFloat()
        val s = if (max == 0.0) 0f else (delta / max).toFloat()
        val v = max.toFloat()
        return floatArrayOf(hueDeg, s, v)
    }

    fun hsvToArgb(hueDeg: Float, saturation: Float, value: Float, alpha: Int = 255): Int {
        val h = ((hueDeg % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return argb(
            alpha.coerceIn(0, 255),
            ((r1 + m) * 255f).roundToInt(),
            ((g1 + m) * 255f).roundToInt(),
            ((b1 + m) * 255f).roundToInt()
        )
    }
}

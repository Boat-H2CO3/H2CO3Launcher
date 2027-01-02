package org.koishi.launcher.h2co3.compose

/**
 * Pure-Kotlin responsive sizing policy shared by dialog hosts, floating overlays and pane layouts.
 * All inputs/outputs are dp values in the current window coordinate space (not physical screen size).
 * Free of Android framework calls so it is covered by local JVM unit tests.
 */
object H2CO3ResponsivePolicy {
    const val DEFAULT_DIALOG_MAX_WIDTH_DP = 560f
    const val DEFAULT_DIALOG_MAX_HEIGHT_DP = 680f
    const val WIDE_DIALOG_MAX_WIDTH_DP = 960f
    const val ABSOLUTE_DIALOG_CAP_WIDTH_DP = 880f
    const val WINDOW_MARGIN_DP = 24f
    const val MIN_DIALOG_WIDTH_DP = 280f

    fun dialogMaxWidth(
        windowWidthDp: Float,
        preferredMaxWidthDp: Float = DEFAULT_DIALOG_MAX_WIDTH_DP,
        fillWidth: Boolean = false
    ): Float {
        val safeWindow = windowWidthDp.coerceAtLeast(160f)
        val available = (safeWindow - WINDOW_MARGIN_DP).coerceAtLeast(120f)
        return (if (fillWidth) {
            minOf(available, WIDE_DIALOG_MAX_WIDTH_DP)
        } else {
            val preferred = preferredMaxWidthDp.coerceIn(240f, ABSOLUTE_DIALOG_CAP_WIDTH_DP)
            minOf(available, preferred)
        }).coerceAtLeast(120f)
    }

    fun dialogMinWidth(windowWidthDp: Float, maxWidthDp: Float): Float {
        return minOf(MIN_DIALOG_WIDTH_DP, maxWidthDp).coerceAtMost(maxWidthDp)
    }

    fun dialogMaxHeight(
        windowHeightDp: Float,
        preferredMaxHeightDp: Float = DEFAULT_DIALOG_MAX_HEIGHT_DP,
        fillHeight: Boolean = false
    ): Float {
        val safeWindow = windowHeightDp.coerceAtLeast(200f)
        val available = (safeWindow - WINDOW_MARGIN_DP).coerceAtLeast(120f)
        if (fillHeight) return available
        val preferred = preferredMaxHeightDp.coerceIn(160f, DEFAULT_DIALOG_MAX_HEIGHT_DP * 2f)
        return minOf(available, preferred).coerceAtLeast(120f)
    }

    fun toastWidthDp(windowWidthDp: Float): Float {
        val w = windowWidthDp.coerceAtLeast(160f)
        return (w * 0.34f).coerceIn(200f, 360f).coerceAtMost(w * 0.85f)
    }

    /**
     * Whether a two-pane layout can give both panes at least [minPaneWidthDp] without cramping text/actions.
     */
    fun canUseSideBySide(windowWidthDp: Float, minPaneWidthDp: Float = 240f): Boolean {
        return windowWidthDp >= (minPaneWidthDp * 2f + 32f)
    }
}

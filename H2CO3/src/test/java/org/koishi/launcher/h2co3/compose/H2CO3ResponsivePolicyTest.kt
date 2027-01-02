package org.koishi.launcher.h2co3.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class H2CO3ResponsivePolicyTest {

    @Test
    fun defaultDialogCapsAtPreferredWidthOnWideScreens() {
        assertEquals(560f, H2CO3ResponsivePolicy.dialogMaxWidth(1280f), 0.001f)
        assertEquals(560f, H2CO3ResponsivePolicy.dialogMaxWidth(1920f), 0.001f)
    }

    @Test
    fun narrowSplitWindowNeverOverflowsAvailableWidth() {
        val maxW = H2CO3ResponsivePolicy.dialogMaxWidth(360f, preferredMaxWidthDp = 560f)
        assertTrue(maxW <= 360f - 24f)
        assertEquals(336f, maxW, 0.001f)
        val minW = H2CO3ResponsivePolicy.dialogMinWidth(360f, maxW)
        assertTrue(minW <= maxW)
    }

    @Test
    fun tinyFreeformWindowStillProducesPositiveBoundedDialog() {
        val maxW = H2CO3ResponsivePolicy.dialogMaxWidth(200f)
        assertTrue(maxW in 120f..176f)
        val maxH = H2CO3ResponsivePolicy.dialogMaxHeight(200f)
        assertTrue(maxH in 120f..176f)
    }

    @Test
    fun landscapeShortWindowCapsDialogHeightToWindow() {
        val maxH = H2CO3ResponsivePolicy.dialogMaxHeight(360f)
        assertEquals(336f, maxH, 0.001f)
        assertTrue(maxH < 360f)
    }

    @Test
    fun tallTabletCapsDialogHeightAtPreferredCapInsteadOfFillingScreen() {
        assertEquals(680f, H2CO3ResponsivePolicy.dialogMaxHeight(1200f), 0.001f)
        assertEquals(520f, H2CO3ResponsivePolicy.dialogMaxHeight(1200f, preferredMaxHeightDp = 520f), 0.001f)
    }

    @Test
    fun fillHeightDialogUsesAvailableWindowHeight() {
        assertEquals(376f, H2CO3ResponsivePolicy.dialogMaxHeight(400f, fillHeight = true), 0.001f)
    }

    @Test
    fun wideFillWidthDialogUsesWideCapBoundedByWindow() {
        assertEquals(960f, H2CO3ResponsivePolicy.dialogMaxWidth(1400f, fillWidth = true), 0.001f)
        assertEquals(696f, H2CO3ResponsivePolicy.dialogMaxWidth(720f, fillWidth = true), 0.001f)
    }

    @Test
    fun customPreferredWidthRespectsAbsoluteSafetyCap() {
        assertEquals(880f, H2CO3ResponsivePolicy.dialogMaxWidth(2000f, preferredMaxWidthDp = 2000f), 0.001f)
        assertEquals(880f, H2CO3ResponsivePolicy.dialogMaxWidth(2000f, preferredMaxWidthDp = 880f), 0.001f)
    }

    @Test
    fun toastWidthNeverExceedsWindowAndCapsForTablets() {
        assertEquals(360f, H2CO3ResponsivePolicy.toastWidthDp(1280f), 0.001f)
        assertEquals(272f, H2CO3ResponsivePolicy.toastWidthDp(800f), 0.001f)
        val tiny = H2CO3ResponsivePolicy.toastWidthDp(320f)
        assertTrue(tiny <= 320f * 0.85f + 0.001f)
        assertTrue(tiny >= 200f)
    }

    @Test
    fun sideBySideThresholdProtectsNarrowSplitWindows() {
        assertFalse(H2CO3ResponsivePolicy.canUseSideBySide(480f))
        assertFalse(H2CO3ResponsivePolicy.canUseSideBySide(480f, minPaneWidthDp = 240f))
        assertTrue(H2CO3ResponsivePolicy.canUseSideBySide(600f, minPaneWidthDp = 240f))
        assertTrue(H2CO3ResponsivePolicy.canUseSideBySide(840f))
    }
}

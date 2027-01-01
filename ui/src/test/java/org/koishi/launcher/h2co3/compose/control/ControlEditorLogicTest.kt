package org.koishi.launcher.h2co3.compose.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlEditorLogicTest {

    @Test
    fun numericParserNonPercentageParsesIntAndTruncatesDecimal() {
        assertEquals(16, StyleNumericInputParser.parse("16", false))
        assertEquals(12, StyleNumericInputParser.parse("12.5", false))
        assertEquals(0, StyleNumericInputParser.parse("0", false))
    }

    @Test
    fun numericParserPercentageScalesByTenAndCapsAtHundredPercent() {
        assertEquals(0, StyleNumericInputParser.parse("0", true))
        assertEquals(205, StyleNumericInputParser.parse("20.5", true))
        assertEquals(500, StyleNumericInputParser.parse("50", true))
        assertEquals(1000, StyleNumericInputParser.parse("100", true))
        assertEquals(1000, StyleNumericInputParser.parse("100.5", true))
        assertEquals(1000, StyleNumericInputParser.parse("250", true))
    }

    @Test
    fun numericParserRejectsMalformedOrUntrimmedInputsWithoutWriting() {
        assertNull(StyleNumericInputParser.parse("", true))
        assertNull(StyleNumericInputParser.parse("abc", false))
        assertNull(StyleNumericInputParser.parse("16abc", false))
        assertNull(StyleNumericInputParser.parse(" 16", false))
        assertNull(StyleNumericInputParser.parse("16 ", false))
        assertNull(StyleNumericInputParser.parse("-5", false))
        assertNull(StyleNumericInputParser.parse("1.2.3", false))
    }

    @Test
    fun numericParserHugePercentageValueDoesNotCrashAndCaps() {
        assertEquals(1000, StyleNumericInputParser.parse("99999999999999999999999999", true))
    }

    @Test
    fun keycodeSnapshotSingleSelectionOnlyHighlightsCurrentSelection() {
        val list = listOf(29, 30, 31)
        assertEquals(listOf(30), KeycodeSelectionLogic.selectionSnapshot(list, true, 30))
        assertEquals(listOf(-1), KeycodeSelectionLogic.selectionSnapshot(list, true, -1))
    }

    @Test
    fun keycodeSnapshotMultiSelectionReturnsDefensiveCopy() {
        val list = mutableListOf(29, 30)
        val snapshot = KeycodeSelectionLogic.selectionSnapshot(list, false, -1)
        assertTrue(snapshot is MutableList<*>)
        (snapshot as MutableList<Int>).clear()
        assertEquals(listOf(29, 30), list)
    }

    @Test
    fun keycodeAddAndRemoveSingleSelectionKeepsButtonSelectionInvariant() {
        val list = mutableListOf(29)
        val next = KeycodeSelectionLogic.onKeycodeAdd(list, true, 40, 29)
        assertEquals(40, next)
        assertEquals(listOf(29), list)

        val allowUnselect = KeycodeSelectionLogic.onKeycodeRemove(list, true, 40)
        assertFalse(allowUnselect)
        assertEquals(listOf(29), list)
    }

    @Test
    fun keycodeAddAndRemoveMultiSelectionUpdatesListInPlace() {
        val list = mutableListOf(29)
        val currentSingle = KeycodeSelectionLogic.onKeycodeAdd(list, false, 30, -1)
        KeycodeSelectionLogic.onKeycodeAdd(list, false, 31, currentSingle)
        assertEquals(listOf(29, 30, 31), list)

        assertTrue(KeycodeSelectionLogic.onKeycodeRemove(list, false, 30))
        assertEquals(listOf(29, 31), list)
        assertTrue(KeycodeSelectionLogic.onKeycodeRemove(list, false, 999))
        assertEquals(listOf(29, 31), list)
    }

    @Test
    fun keycodeRemoveDuplicatesRemovesOnlyFirstMatchLikeLegacyLoop() {
        val list = mutableListOf(29, 29, 30)
        KeycodeSelectionLogic.onKeycodeRemove(list, false, 29)
        assertEquals(listOf(29, 30), list)
    }

    @Test
    fun dimensionMaxUsesPercentageCapAndAbsoluteFloor() {
        assertEquals(1000, ControlDimensionLogic.maxDimensionInDp(true, 360))
        assertEquals(1000, ControlDimensionLogic.maxDimensionInDp(true, 5000))
        assertEquals(360, ControlDimensionLogic.maxDimensionInDp(false, 360))
        assertEquals(10, ControlDimensionLogic.maxDimensionInDp(false, 2))
        assertEquals(10, ControlDimensionLogic.maxDimensionInDp(false, 0))
    }

    @Test
    fun dimensionLabelFormatsPercentageRawTenthsAndAbsoluteDp() {
        assertEquals("25.0 %", ControlDimensionLogic.formatDimensionLabel(true, 250, 48))
        assertEquals("12.5 %", ControlDimensionLogic.formatDimensionLabel(true, 125, 48))
        assertEquals("48 dp", ControlDimensionLogic.formatDimensionLabel(false, 250, 48))
    }
}
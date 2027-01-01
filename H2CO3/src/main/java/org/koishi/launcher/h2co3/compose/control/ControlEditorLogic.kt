package org.koishi.launcher.h2co3.compose.control

/**
 * Pure, JVM-testable logic extracted from the Compose control-editor dialogs.
 * Called directly by production code in :H2CO3 (style sliders, keycode picker
 * and view editor dialogs) so unit tests exercise the real runtime rules.
 */
object StyleNumericInputParser {
    private val numberPattern = Regex("\\d+(\\.\\d+)?")

    /**
     * Parses exact numeric input from EditDialog.
     * Returns null when input does not match the numeric pattern (caller leaves value unchanged).
     * Percentage values are capped at 100 and scaled x10 (0..1000 internal units), matching legacy rules.
     */
    fun parse(raw: String, isPercentage: Boolean): Int? {
        if (!raw.matches(numberPattern)) return null
        var progress = raw.toFloat()
        return if (isPercentage) {
            if (progress > 100f) progress = 100f
            (progress * 10f).toInt()
        } else {
            progress.toInt()
        }
    }
}

object KeycodeSelectionLogic {
    /** Builds the list of keycodes to highlight for a key button. */
    fun selectionSnapshot(list: List<Int>, singleSelection: Boolean, currentSingleSelection: Int): ArrayList<Int> {
        val snapshot = ArrayList<Int>()
        if (singleSelection) {
            snapshot.add(currentSingleSelection)
        } else {
            snapshot.addAll(list)
        }
        return snapshot
    }

    /** Applies keycode-add callback semantics; returns the updated single-selection value. */
    fun onKeycodeAdd(list: MutableList<Int>, singleSelection: Boolean, keycode: Int, currentSingleSelection: Int): Int {
        return if (singleSelection) {
            keycode
        } else {
            list.add(keycode)
            currentSingleSelection
        }
    }

    /**
     * Applies keycode-remove callback semantics.
     * Returns true if a keycode should be unselected/removed from UI highlight
     * (multi-select removes the first matching entry; single-select keeps the button selected).
     */
    fun onKeycodeRemove(list: MutableList<Int>, singleSelection: Boolean, keycode: Int): Boolean {
        if (singleSelection) return false
        for (j in list.indices) {
            if (list[j] == keycode) {
                list.removeAt(j)
                break
            }
        }
        return true
    }
}

object ControlDimensionLogic {
    const val PERCENTAGE_MAX = 1000
    const val MIN_ABSOLUTE_MAX = 10

    fun maxDimensionInDp(isPercentage: Boolean, screenLimitInDp: Int): Int {
        return if (isPercentage) PERCENTAGE_MAX else screenLimitInDp.coerceAtLeast(MIN_ABSOLUTE_MAX)
    }

    fun formatDimensionLabel(isPercentage: Boolean, percentageRawSize: Int, absoluteSize: Int): String {
        return if (isPercentage) "${percentageRawSize / 10f} %" else "$absoluteSize dp"
    }
}
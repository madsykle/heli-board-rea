// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import kotlin.math.abs
import kotlin.math.roundToInt

/** Drawing adjustments leave hit boxes alone. Wider Return is a separate layout opt-in. */
object LabsDarkStyle {
    const val PREF_KEY = "labs_refined_dark"
    const val WIDE_RETURN = "labs_wide_return"

    // Latest parsed portrait row only. Compare estimated cap widths on the same grid.
    internal data class ReturnWidths(val original: Int, val adjusted: Int, val target: Int)
    internal var returnWidths: ReturnWidths? = null
        private set

    internal fun measureReturn(before: Float, after: Float, base: Int, gap: Int, panel: Int) {
        returnWidths = ReturnWidths((before * base).roundToInt() - gap,
            (after * base).roundToInt() - gap, (panel * 249f / 1080f).roundToInt())
    }

    // Most recent visible inline autofill row, in pixels. No content or view references.
    internal var lastAutofillFit: AutofillFit? = null

    const val PANEL = 0xEB19191B.toInt()
    const val KEY = 0xB84C4C4E.toInt()
    const val POPUP = 0xFF626265.toInt()
    const val TEXT = 0xFFFAFAFC.toInt()
    const val SUGGESTION = 0xFFD0D0D4.toInt()
    const val SECONDARY = 0xFFD1D1D5.toInt()
    const val PILL = 0xFF707073.toInt()
    const val ORIGINAL_PILL = 0x2EFFFFFF

    // The reference has 9 px outer gutters at 525 px. Interpolate between the edges
    // of the outer caps. Only the expanding side needs the half-gap collision limit.
    private const val GUTTER_RATIO = 9f / 525f
    private const val CAP_RATIO = 89f / 1080f

    @JvmStatic
    fun inset(edge: Int, panel: Int, gap: Int): Int {
        if (gap <= 0 || panel <= gap) return 0
        val extra = (panel * GUTTER_RATIO - gap * 0.5f).coerceIn(0f, gap * 0.7f)
        return (extra * (panel - 2f * edge) / (panel - gap)).roundToInt().coerceAtLeast(-(gap / 2))
    }

    @JvmStatic
    fun trimModifier(width: Int, panel: Int) =
        (width - (panel * 58f / 525f).roundToInt()).coerceIn(0, width.coerceAtLeast(0) / 5)

    // The same physical grid supplies both measurements. Keep only the last pair of
    // integer errors, in pixels, so a phone rotation never mixes two different scales.
    internal var originalError = 0
        private set
    internal var refinedError = 0
        private set
    internal var measuredEdges = 0
        private set

    internal var originalCapError = 0
        private set
    internal var refinedCapError = 0
        private set

    internal fun measureCap(panel: Int, original: Int, refined: Int) {
        val target = (panel * CAP_RATIO).roundToInt()
        originalCapError += abs(original - target)
        refinedCapError += abs(refined - target)
    }

    internal fun measureEdge(panel: Int, original: Int, refined: Int, first: Boolean) {
        val target = (panel * GUTTER_RATIO).roundToInt()
        if (first) {
            originalError = 0
            refinedError = 0
            measuredEdges = 0
            originalCapError = 0
            refinedCapError = 0
        }
        originalError += abs(original - target)
        refinedError += abs(refined - target)
        measuredEdges++
    }

    @JvmStatic
    fun allowsField(inputType: Int, imeOptions: Int) = inputType != 0 &&
        touchFieldEligible(false, false, false, inputType, imeOptions)
}

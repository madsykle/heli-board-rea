// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.view.MotionEvent
import helium314.keyboard.latin.utils.ToolbarMode
import kotlin.random.Random

/** Fast start and zero final velocity. Only used by the two opt-in reveal animations. */
internal object LabsRevealCurve : android.animation.TimeInterpolator {
    override fun getInterpolation(input: Float): Float {
        val remaining = 1f - input.coerceIn(0f, 1f)
        return 1f - remaining * remaining * remaining
    }

    fun stripStart(correction: Boolean) = if (correction) 0.94f else 0.8f
}

internal enum class StripFeature(val key: String) {
    ROLES("labs_strip_roles"), WIDTHS("labs_strip_widths"), PILL("labs_strip_pill"),
    REVEAL("labs_strip_reveal");

    val bit get() = 1 shl ordinal
}

/** A queued action must still belong to the visible card or candidate that received it. */
internal fun currentStripAction(current: Boolean, shown: Boolean, attached: Boolean) =
    current && shown && attached

/** A filtered row retains the engine's typed entry. A later composition does not. */
internal fun currentStripComposition(sameEntry: Boolean, displayed: String?, composing: String?) =
    sameEntry && !displayed.isNullOrEmpty() && displayed == composing

internal class RemainingStrip<T>(val candidates: ArrayList<T>, val correcting: Boolean)

/** Filter the display copy only. Keep index zero even for a dictionary-backed literal. */
internal inline fun <T> remainingStripCandidates(
    size: Int, removed: String, correcting: Boolean, roles: Boolean,
    info: (Int) -> T, word: (T) -> String,
): RemainingStrip<T> {
    val remaining = ArrayList<T>(size)
    val typed = info(0)
    remaining.add(typed)
    val lostCorrection = correcting && size > 1 && word(info(1)) == removed
    for (i in 1 until size) {
        val candidate = info(i)
        val text = word(candidate)
        if (text == removed) continue
        // Do not promote the override copy into the centre when its correction disappears.
        if (roles && lostCorrection && i == 2 && text.equals(word(typed), ignoreCase = true)) continue
        remaining.add(candidate)
    }
    return RemainingStrip(remaining, correcting && size > 1 && !lostCorrection)
}

/** Once a press starts on the bin, never turn the same gesture into a candidate click. */
internal class StripRemoveGesture {
    enum class Result { PASS, CONSUME, REMOVE }

    private var captured = false
    private var armed = false

    fun handle(action: Int, inside: Boolean): Result {
        if (action == MotionEvent.ACTION_DOWN) {
            captured = inside
            armed = inside
        }
        if (!captured) return Result.PASS
        if (!inside || action == MotionEvent.ACTION_POINTER_DOWN) armed = false
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) {
            captured = false
            if (action == MotionEvent.ACTION_UP && armed) return Result.REMOVE
        }
        return Result.CONSUME
    }
}

/** Compare the original fixed reservation with the measured content and close control. */
internal data class AutofillFit(val originalExcess: Int, val measuredExcess: Int)

internal fun autofillFit(strip: Int, content: Int, close: Int, originalReservation: Int): AutofillFit? {
    if (strip <= 0 || content < 0 || close <= 0 || originalReservation <= 0) return null
    val original = (strip - originalReservation).coerceAtLeast(0)
    return AutofillFit((original + close - strip).coerceAtLeast(0),
        (content + close - strip).coerceAtLeast(0))
}

/** Null preserves the parent's visibility verbatim, including the inline-suggestion workaround.
 * On return from a utility panel the refined strip must have exactly one active row. */
internal fun toolbarOnStripReturn(parentVisible: Boolean, refinedMode: ToolbarMode?): Boolean? =
    if (!parentVisible || refinedMode == null || refinedMode == ToolbarMode.HIDDEN) null
    else refinedMode == ToolbarMode.TOOLBAR_KEYS

/** The caller has verified the current composing word at index zero. */
internal fun showStripRow(
    typing: Boolean, obsolete: Boolean, hasCandidate: Boolean, correcting: Boolean,
    quote: Boolean, comparing: Boolean,
): Boolean {
    if (typing && !obsolete && hasCandidate) return true
    // retrieveOlderSuggestions keeps the literal current even when completions are stale.
    // Preserve the original comparison population and never highlight a stale correction.
    return quote && !comparing && !correcting && (typing || obsolete)
}

/** Use the measured cell on every draw, including after rotation and toolbar resizes. */
internal inline fun drawCorrectionPill(
    enabled: Boolean, width: Int, height: Int, inset: Int, refinedDark: Boolean = false,
    draw: (left: Float, top: Float, right: Float, bottom: Float, radius: Float) -> Unit,
) {
    if (!enabled || width <= 2 * inset || height <= 0) return
    val top = if (refinedDark) height * 0.15f else height / 8f
    val radius = minOf(height / 2f - top, (width - 2 * inset) / 2f)
    draw(inset.toFloat(), top, (width - inset).toFloat(), height - top, radius)
}

internal class StripSlots(val indices: IntArray, val overflow: Int)

/** Keep original indices. MoreSuggestions needs the undisplayed tail to be contiguous. */
internal inline fun stripSlots(
    size: Int, correcting: Boolean, roles: Boolean, extraCapacity: Int,
    word: (Int) -> String, emoji: (Int) -> Boolean,
): StripSlots {
    val slots = IntArray(3 + extraCapacity) { -1 }
    if (roles) {
        // Capitalisation alone can set willAutoCorrect without inserting an override at 2.
        slots[0] = if (correcting && size > 2 && word(2).equals(word(0), ignoreCase = true)
            && word(2) != word(1)) 2 else 0
    }
    var next = 1
    var used = 3
    while (next < size) {
        val i = next
        // Never skip the actual correction, even if its label equals the original.
        if (roles && !(correcting && i == 1) &&
            (i == slots[0] || word(i) == word(0) || slots.any { it >= 0 && word(it) == word(i) })) {
            next++
            continue
        }
        val position = when {
            slots[1] == -1 -> 1
            slots[0] == -1 -> 0
            slots[2] == -1 -> 2
            used < slots.size && emoji(i) -> used++
            else -> break
        }
        slots[position] = i
        next++
    }
    return StripSlots(if (used == slots.size) slots else slots.copyOf(used), next)
}

/** Detector offsets include view padding. Remove only the style's vertical shift. */
internal fun overflowSlideOffset(enabled: Boolean, exploring: Boolean, detectorY: Int, padding: Int): Int? =
    if (enabled && !exploring) detectorY + padding else null

internal fun overflowCellContains(x: Int, y: Int, left: Int, top: Int, width: Int, height: Int) =
    x >= left && x < left + width && y >= top && y < top + height

/** Compare both detectors against the same visible cell. No labels or coordinates survive. */
internal data class OverflowCounts(val slides: Long = 0, val original: Long = 0, val aligned: Long = 0) {
    fun record(originalHit: Boolean, alignedHit: Boolean) = OverflowCounts(
        slides + 1, original + (if (originalHit) 1 else 0), aligned + (if (alignedHit) 1 else 0))
}

internal enum class StripMetric {
    FIELDS, RUNS, PICKS, DELETES, LITERALS, CORRECTIONS, REVERTS,
    PREFIX_ONE, CENTER_ONE, ANY_ONE, PREFIX_TWO, CENTER_TWO, ANY_TWO
}

// Preserve the original three A/B blocks followed by their three daily counters.
// Append each subsequent feature as two arms and one daily counter.
private const val ORIGINAL_FEATURES = 3
private val armSize = StripMetric.entries.size
private val featureSize = 2 * armSize + 1
internal class StripCounts(val values: LongArray = LongArray(featureSize * StripFeature.entries.size)) {
    fun dailyIndex(feature: StripFeature) = if (feature.ordinal < ORIGINAL_FEATURES)
        ORIGINAL_FEATURES * 2 * armSize + feature.ordinal else (feature.ordinal + 1) * featureSize - 1

    fun alwaysOnRuns(feature: StripFeature) = values[dailyIndex(feature)]

    fun base(feature: StripFeature, treatment: Boolean): Int {
        val stride = if (feature.ordinal < ORIGINAL_FEATURES) 2 * armSize else featureSize
        return feature.ordinal * stride + if (treatment) armSize else 0
    }

    var overflow = OverflowCounts()
    fun snapshot() = StripCounts(values.copyOf()).also { it.overflow = overflow }
}

/** Main thread only. No candidate or editor data survives a callback. */
internal class StripTrial(private val toss: () -> Boolean = { Random.nextBoolean() }) {
    val counts = StripCounts()
    var enabled = 0
        private set
    var treatment = 0
        private set
    var comparing = false
        private set
    private var fields = 0
    private var runs = 0
    private var pendingPick = 0
    private var pickedAt = 0L
    private var correcting = false
    private var lastCorrection = 0
    var dirty = false
        private set

    fun start(mask: Int, compare: Boolean = false) {
        if (enabled == mask && comparing == compare) return
        finish()
        if (mask == 0) return
        enabled = mask
        comparing = compare
        if (!compare) {
            treatment = mask
            return
        }
        for (feature in StripFeature.entries) {
            if (mask and feature.bit != 0 && toss()) treatment = treatment or feature.bit
        }
    }

    fun finish() {
        interrupt()
        enabled = 0
        treatment = 0
        comparing = false
        fields = 0
    }

    fun interrupt() {
        endRun()
        pendingPick = 0
        lastCorrection = 0
    }

    fun endRun() {
        runs = 0
        correcting = false
    }

    private fun add(mask: Int, metric: StripMetric) {
        if (mask == 0 || (!comparing && metric != StripMetric.RUNS)) return
        for (feature in StripFeature.entries) {
            if (mask and feature.bit == 0) continue
            val index = if (comparing) counts.base(feature, treatment and feature.bit != 0) + metric.ordinal
                else counts.dailyIndex(feature)
            counts.values[index]++
        }
        dirty = true
    }

    fun slide(originalHit: Boolean, alignedHit: Boolean) {
        counts.overflow = counts.overflow.record(originalHit, alignedHit)
        dirty = true
    }

    fun saved() { dirty = false }

    fun shouldReveal(eligible: Boolean) = eligible && treatment and StripFeature.REVEAL.bit != 0 &&
        runs and StripFeature.REVEAL.bit == 0

    fun drawn(pending: Boolean, revealEligible: Boolean = false): Int {
        correcting = pending
        var mask = if (pending) enabled else enabled and StripFeature.PILL.bit.inv()
        if (!revealEligible) mask = mask and StripFeature.REVEAL.bit.inv()
        add(mask and fields.inv(), StripMetric.FIELDS)
        add(mask and runs.inv(), StripMetric.RUNS)
        fields = fields or mask
        runs = runs or mask
        return mask
    }

    fun edit() { correcting = false }

    fun pick(mask: Int, literal: Boolean, now: Long) {
        add(mask, StripMetric.PICKS)
        if (literal) add(mask, StripMetric.LITERALS)
        pendingPick = mask
        pickedAt = now
    }

    fun nextKey(delete: Boolean, now: Long) {
        if (delete && now - pickedAt in 0L..1500L) add(pendingPick, StripMetric.DELETES)
        pendingPick = 0
    }

    fun commit(replaced: Boolean) {
        lastCorrection = if (replaced && correcting) runs else 0
        add(lastCorrection, StripMetric.CORRECTIONS)
        endRun()
    }

    fun revert() {
        add(lastCorrection, StripMetric.REVERTS)
        lastCorrection = 0
    }

    fun hit(prefix: Int, center: Boolean, any: Boolean) {
        // Only layout changes participate in candidate hit-rate comparisons.
        val mask = enabled and (StripFeature.ROLES.bit or StripFeature.WIDTHS.bit)
        add(mask, if (prefix == 1) StripMetric.PREFIX_ONE else StripMetric.PREFIX_TWO)
        if (center) add(mask, if (prefix == 1) StripMetric.CENTER_ONE else StripMetric.CENTER_TWO)
        if (any) add(mask, if (prefix == 1) StripMetric.ANY_ONE else StripMetric.ANY_TWO)
    }
}

// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.view.inputmethod.EditorInfo
import helium314.keyboard.latin.utils.InputTypeUtils
import kotlin.math.roundToInt
import kotlin.random.Random

private const val TOP_OFFSET_PX = 28
private const val MIDDLE_OFFSET_PX = 14
private const val BOTTOM_OFFSET_PX = 16

/** Keyboard-local coordinates, after view padding. Unsupported row geometry disables the trial. */
internal fun touchCorrectionPx(y: Int, centres: IntArray): Int {
    if (centres.size != 3 || centres[0] >= centres[1] || centres[1] >= centres[2]) return 0
    if (y <= centres[0]) return TOP_OFFSET_PX
    if (y >= centres[2]) return BOTTOM_OFFSET_PX
    val top = y <= centres[1]
    val start = if (top) TOP_OFFSET_PX else MIDDLE_OFFSET_PX
    val end = if (top) MIDDLE_OFFSET_PX else BOTTOM_OFFSET_PX
    val i = if (top) 0 else 1
    val fraction = (y - centres[i]).toDouble() / (centres[i + 1] - centres[i])
    return (start + fraction * (end - start)).roundToInt()
}

// SettingsValues can be cached across restarts even if the editor changes its privacy flags.
internal fun touchFieldEligible(
    incognito: Boolean, password: Boolean, noLearning: Boolean, inputType: Int, imeOptions: Int,
): Boolean = !incognito && !password && !noLearning &&
    !InputTypeUtils.isAnyPasswordInputType(inputType) &&
    (imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) == 0

internal enum class TouchArm { CONTROL, CORRECTED }

internal data class TouchOutcome(val arm: TouchArm, val bucket: Int, val generation: Long)

internal data class TouchMetrics(
    val taps: Long, val sumDy: Long, val deletes: Long, val corrections: Long, val reverts: Long,
)

// Two field counts, then five integers per arm and bucket. Totals are derived on the Labs screen.
private const val METRICS = 5
internal const val TRIAL_SIZE = 2 + 2 * TOUCH_BUCKET_COUNT * METRICS
private fun base(arm: TouchArm, bucket: Int) = 2 + (arm.ordinal * TOUCH_BUCKET_COUNT + bucket) * METRICS

internal class TouchResults(private val counts: LongArray) {
    fun fields(arm: TouchArm) = counts[arm.ordinal]

    fun metrics(arm: TouchArm, bucket: Int? = null) =
        aggregate(arm, if (bucket == null) 0 until TOUCH_BUCKET_COUNT else bucket..bucket)

    // Pool the three columns before dividing, so sparse keys cannot outweigh a busy column.
    fun row(arm: TouchArm, row: Int) = aggregate(arm, row * 3 until row * 3 + 3)

    private fun aggregate(arm: TouchArm, indices: IntRange): TouchMetrics {
        fun sum(column: Int) = indices.sumOf { counts[base(arm, it) + column] }
        return TouchMetrics(sum(0), sum(1), sum(2), sum(3), sum(4))
    }
}

/** UI-thread session state. The owner synchronizes counter writes with snapshots and AC timeouts. */
internal class TouchTrial(private val toss: () -> Boolean = { Random.nextBoolean() }) {
    val counts = LongArray(TRIAL_SIZE)
    var arm: TouchArm? = null
        private set
    private var countedField = false
    private var generation = 0L
    private var lastBucket = -1
    private var lastTime = 0L

    fun start(enabled: Boolean, eligible: Boolean) {
        if (!enabled || !eligible) return finish()
        if (arm == null) {
            arm = if (toss()) TouchArm.CORRECTED else TouchArm.CONTROL
        }
    }

    fun finish() {
        arm = null
        countedField = false
        interrupt()
    }

    fun interrupt() {
        lastBucket = -1
    }

    fun tap(bucket: Int, dy: Int, time: Long) {
        val group = arm ?: return
        // Count fields with at least one supported letter tap, excluding numeric and empty fields.
        if (!countedField) {
            counts[group.ordinal]++
            countedField = true
        }
        val index = base(group, bucket)
        counts[index]++
        counts[index + 1] += dy.toLong()
        lastBucket = bucket
        lastTime = time
    }

    fun delete(time: Long) {
        val group = arm ?: return
        if (lastBucket >= 0 && time - lastTime in 0L..LabsKeyBoost.DELETE_WINDOW_MS) {
            counts[base(group, lastBucket) + 2]++
        }
        interrupt()
    }

    /** Only a word ending in a measured letter tap has a meaningful bucket. */
    fun commit(corrected: Boolean): TouchOutcome? {
        val group = arm ?: return null
        val bucket = lastBucket
        interrupt()
        return if (corrected && bucket >= 0) TouchOutcome(group, bucket, generation) else null
    }

    fun settle(outcome: TouchOutcome, reverted: Boolean) {
        if (outcome.generation != generation) return
        val index = base(outcome.arm, outcome.bucket)
        counts[index + 3]++
        if (reverted) counts[index + 4]++
    }

    fun reset() {
        generation++
        interrupt()
        countedField = false
        counts.fill(0L)
    }
}

// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabsStripTest {
    private fun slots(vararg candidates: String, correcting: Boolean = false, roles: Boolean = true,
                      extras: Int = 0) =
        stripSlots(candidates.size, correcting, roles, extras, { candidates[it] }) { candidates[it] == "🙂" }

    @Test
    fun correctionBindsTheActualOverrideAndLeavesEngineOrderAlone() {
        val words = arrayOf("tst", "test", "Tst", "toast", "tent")
        val original = words.copyOf()
        val row = slots(*words, correcting = true)
        assertContentEquals(intArrayOf(2, 1, 3), row.indices)
        assertEquals(4, row.overflow)
        assertContentEquals(original, words)
    }

    @Test
    fun capitalizationOnlyDoesNotStealTheAlternative() {
        val row = slots("test", "Test", "testing", correcting = true)
        assertContentEquals(intArrayOf(0, 1, 2), row.indices)
        assertEquals(3, row.overflow)
    }

    @Test
    fun skipsRepeatedLiteralAndLeavesUnavailableChoicesBlank() {
        assertContentEquals(intArrayOf(0, 2, -1), slots("te", "te", "test", "test").indices)
        assertContentEquals(intArrayOf(0, -1, -1), slots("test", "test").indices)
        assertContentEquals(intArrayOf(0, 1, -1), slots("te", "test").indices)
    }

    @Test
    fun widthsAloneKeepTypingOrder() {
        assertContentEquals(intArrayOf(2, 1, 3), slots("te", "test", "ten", "tea", roles = false).indices)
        assertContentEquals(intArrayOf(-1, 1, -1), slots("te", "test", roles = false).indices)
    }

    @Test
    fun onlyContiguousExtraEmojiFitAndOverflowNeverSkipsAWord() {
        val row = slots("te", "test", "ten", "🙂", "tea", "🙂", extras = 2)
        assertContentEquals(intArrayOf(0, 1, 2, 3), row.indices)
        assertEquals(4, row.overflow)
        assertEquals(3, slots("te", "test", "ten", "🙂").overflow)
        assertEquals(3, slots("te", "test", "ten", "tea", "🙂", extras = 2).overflow)
    }

    private fun StripTrial.count(feature: StripFeature, metric: StripMetric, on: Boolean = true) =
        counts.values[counts.base(feature, on) + metric.ordinal]

    @Test
    fun disabledAndInterruptedFieldsCannotContribute() {
        val trial = StripTrial { error("disabled trial should never toss") }
        trial.start(0)
        trial.drawn(true)
        trial.commit(true)
        trial.revert()
        assertFalse(trial.dirty)
        assertTrue(trial.counts.values.all { it == 0L })
    }

    @Test
    fun assignmentIsIndependentAndStableAcrossRestarts() {
        val tosses = listOf(true, false, false, true).iterator()
        val trial = StripTrial { tosses.next() }
        val mask = StripFeature.ROLES.bit or StripFeature.WIDTHS.bit
        trial.start(mask)
        trial.drawn(false)
        trial.start(mask)
        trial.drawn(false)
        assertEquals(StripFeature.ROLES.bit, trial.treatment)
        assertEquals(1L, trial.count(StripFeature.ROLES, StripMetric.RUNS))
        assertEquals(1L, trial.count(StripFeature.WIDTHS, StripMetric.RUNS, false))
        trial.interrupt()
        trial.start(mask)
        trial.drawn(false)
        assertEquals(1L, trial.count(StripFeature.ROLES, StripMetric.FIELDS))
        assertEquals(2L, trial.count(StripFeature.ROLES, StripMetric.RUNS))
        trial.finish()
        trial.start(mask)
        assertEquals(StripFeature.WIDTHS.bit, trial.treatment)
    }

    @Test
    fun quickDeleteIsOnlyTheNextKeyInTheSameSession() {
        val feature = StripFeature.ROLES
        val trial = StripTrial { true }
        trial.start(feature.bit)
        fun pick() {
            trial.pick(trial.drawn(false), literal = true, now = 100)
            trial.commit(false)
        }
        pick()
        trial.nextKey(true, 1600)
        trial.nextKey(true, 1600)
        pick()
        trial.nextKey(true, 1601)
        pick()
        trial.nextKey(false, 101)
        trial.nextKey(true, 102)
        pick()
        trial.interrupt()
        trial.nextKey(true, 101)
        assertEquals(4L, trial.count(feature, StripMetric.PICKS))
        assertEquals(4L, trial.count(feature, StripMetric.LITERALS))
        assertEquals(1L, trial.count(feature, StripMetric.DELETES))
    }

    @Test
    fun pillCountsOnlyDrawnPendingCorrectionsInBothArms() {
        for (on in listOf(false, true)) {
            val feature = StripFeature.PILL
            val trial = StripTrial { on }
            trial.start(feature.bit)
            assertEquals(0, trial.drawn(false))
            trial.commit(true)
            trial.revert()
            trial.drawn(true)
            trial.drawn(true)
            trial.commit(true)
            trial.revert()
            trial.revert()
            trial.drawn(true)
            trial.edit()
            trial.commit(true)
            trial.revert()
            assertEquals(2L, trial.count(feature, StripMetric.RUNS, on))
            assertEquals(1L, trial.count(feature, StripMetric.CORRECTIONS, on))
            assertEquals(1L, trial.count(feature, StripMetric.REVERTS, on))
        }
    }

    @Test
    fun prefixHitsAreSeparateFromPillOutcomes() {
        val trial = StripTrial { true }
        trial.start(StripFeature.ROLES.bit or StripFeature.PILL.bit)
        trial.drawn(true)
        trial.hit(1, center = false, any = true)
        trial.hit(2, center = true, any = true)
        assertEquals(0L, trial.count(StripFeature.ROLES, StripMetric.CENTER_ONE))
        assertEquals(1L, trial.count(StripFeature.ROLES, StripMetric.ANY_ONE))
        assertEquals(1L, trial.count(StripFeature.ROLES, StripMetric.CENTER_TWO))
        assertEquals(0L, trial.count(StripFeature.PILL, StripMetric.PREFIX_TWO))
    }
}

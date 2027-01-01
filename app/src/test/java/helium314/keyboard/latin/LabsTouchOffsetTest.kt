// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.text.InputType
import android.view.inputmethod.EditorInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LabsTouchOffsetTest {
    @Test
    fun rateChangesNormalizeUnequalArmsAndKeepMissingDataDistinctFromZero() {
        assertNull(rateChange(0, 0, 2, 15, 100.0))
        assertNull(rateChange(2, 15, 0, 0, 1000.0))
        assertEquals(0.0, rateChange(1, 10, 10, 100, 100.0))
        assertEquals(-5.0, rateChange(3, 100, 5, 200, 1000.0)!!, 0.0001)
        assertEquals(11.8, rateChange(14, 100, 258, 1000, 100.0)!!, 0.0001)
    }

    @Test
    fun rowAveragesPoolTapsAcrossColumnsWithoutMixingRowsOrArms() {
        val trial = TouchTrial { true }
        trial.start(true, true)
        trial.tap(0, -15, 1)
        repeat(3) { trial.tap(2, 5, 2) }
        trial.delete(10)
        trial.tap(3, 9, 20)
        val results = TouchResults(trial.counts)
        assertEquals(TouchMetrics(4, 0, 1, 0, 0), results.row(TouchArm.CORRECTED, 0))
        assertEquals(9L, results.row(TouchArm.CORRECTED, 1).sumDy)
        assertEquals(0L, results.row(TouchArm.CONTROL, 0).taps)
    }

    @Test
    fun horizontalThirdSplitsTheKeyboard() {
        assertEquals(0, touchHorizontalThird(0, 300))
        assertEquals(0, touchHorizontalThird(99, 300))
        assertEquals(1, touchHorizontalThird(100, 300))
        assertEquals(1, touchHorizontalThird(199, 300))
        assertEquals(2, touchHorizontalThird(200, 300))
        assertEquals(2, touchHorizontalThird(299, 300))
        assertEquals(1, touchHorizontalThird(50, 0))
    }

    @Test
    fun rowIndexUsesTheLetterRowTops() {
        val tops = intArrayOf(0, 100, 200)
        assertEquals(0, touchRowIndex(tops, 0))
        assertEquals(0, touchRowIndex(tops, 50))
        assertEquals(1, touchRowIndex(tops, 100))
        assertEquals(2, touchRowIndex(tops, 200))
        assertEquals(2, touchRowIndex(tops, 250))
        assertEquals(0, touchRowIndex(tops, -10))
        assertEquals(0, touchRowIndex(IntArray(0), 123))
    }

    @Test
    fun extraLetterRowsClampToTheBottomBucket() {
        val tops = intArrayOf(0, 100, 200, 300)
        assertEquals(2, touchRowIndex(tops, 300))
        assertEquals(2, touchRowIndex(tops, 350))
    }

    @Test
    fun bucketIndexIsRowMajor() {
        val tops = intArrayOf(0, 100, 200)
        assertEquals(0, touchBucketIndex(tops, 0, 0, 300))
        assertEquals(1, touchBucketIndex(tops, 0, 150, 300))
        assertEquals(2, touchBucketIndex(tops, 0, 250, 300))
        assertEquals(3, touchBucketIndex(tops, 100, 0, 300))
        assertEquals(5, touchBucketIndex(tops, 100, 250, 300))
        assertEquals(7, touchBucketIndex(tops, 200, 150, 300))
    }

    @Test
    fun bucketComputesMeanAndStandardDeviation() {
        val bucket = TouchOffsetBucket(
            count = 2,
            sumDx = 4,
            sumDy = -4,
            sumDx2 = 10,
            sumDy2 = 10,
        )
        assertEquals(2.0, bucket.meanDx, 1e-9)
        assertEquals(-2.0, bucket.meanDy, 1e-9)
        assertEquals(1.0, bucket.stdDx, 1e-9)
        assertEquals(1.0, bucket.stdDy, 1e-9)
    }

    @Test
    fun emptyBucketHasZeroStats() {
        val bucket = TouchOffsetBucket()
        assertEquals(0.0, bucket.meanDx, 0.0)
        assertEquals(0.0, bucket.meanDy, 0.0)
        assertEquals(0.0, bucket.stdDx, 0.0)
        assertEquals(0.0, bucket.stdDy, 0.0)
    }

    @Test
    fun interpolatesBetweenActualRowCentresAndClampsOutside() {
        val centres = intArrayOf(80, 220, 380)
        assertEquals(28, touchCorrectionPx(-1, centres))
        assertEquals(28, touchCorrectionPx(80, centres))
        assertEquals(21, touchCorrectionPx(150, centres))
        assertEquals(14, touchCorrectionPx(220, centres))
        assertEquals(15, touchCorrectionPx(300, centres))
        assertEquals(16, touchCorrectionPx(380, centres))
        assertEquals(16, touchCorrectionPx(500, centres))
        for (y in 0..470) {
            val step = touchCorrectionPx(y + 1, centres) - touchCorrectionPx(y, centres)
            assertTrue(step in -1..1)
        }
    }

    @Test
    fun malformedOrUnsupportedRowsDisableCorrection() {
        for (centres in listOf(intArrayOf(), intArrayOf(0, 1), intArrayOf(1, 2, 3, 4),
                intArrayOf(100, 100, 200), intArrayOf(200, 100, 300))) {
            assertEquals(0, touchCorrectionPx(120, centres))
        }
    }

    @Test
    fun excludesPrivateFieldsEvenWithStaleSettings() {
        val text = InputType.TYPE_CLASS_TEXT
        assertTrue(touchFieldEligible(false, false, false, text, 0))
        assertFalse(touchFieldEligible(true, false, false, text, 0))
        assertFalse(touchFieldEligible(false, true, false, text, 0))
        assertFalse(touchFieldEligible(false, false, true, text, 0))
        assertFalse(touchFieldEligible(false, false, false, text,
            EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) {
            assertFalse(touchFieldEligible(false, false, false, text or variation, 0))
        }
        assertFalse(touchFieldEligible(false, false, false,
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD, 0))
    }

    @Test
    fun onlyEligibleEnabledFieldsDrawOnceAcrossViewRestarts() {
        var draws = 0
        val trial = TouchTrial { ++draws == 1 }
        trial.start(false, true)
        trial.start(true, false)
        trial.tap(0, 20, 0)
        assertNull(trial.arm)
        assertEquals(0, draws)
        assertTrue(trial.counts.all { it == 0L })
        trial.start(true, true)
        trial.tap(0, 2, 10)
        trial.interrupt()
        trial.start(true, true)
        trial.tap(8, -3, 50)
        assertEquals(TouchArm.CORRECTED, trial.arm)
        assertEquals(1, draws)
        trial.finish()
        trial.start(true, true)
        trial.delete(60)
        trial.tap(3, 17, 70)
        assertEquals(TouchArm.CONTROL, trial.arm)
        assertEquals(2, draws)
        val results = TouchResults(trial.counts)
        assertEquals(1L, results.fields(TouchArm.CORRECTED))
        assertEquals(1L, results.fields(TouchArm.CONTROL))
        assertEquals(TouchMetrics(2, -1, 0, 0, 0), results.metrics(TouchArm.CORRECTED))
        assertEquals(TouchMetrics(1, 17, 0, 0, 0), results.metrics(TouchArm.CONTROL))
        trial.start(false, true)
        assertNull(trial.arm)
    }

    @Test
    fun quickDeleteBelongsOnlyToTheLatestUninterruptedTap() {
        val trial = TouchTrial { false }
        trial.start(true, true)
        trial.tap(0, 1, 50)
        trial.tap(8, -1, 100)
        trial.delete(1600)
        trial.delete(1600)
        trial.tap(1, 1, 1700)
        trial.delete(3201)
        trial.tap(2, 1, 3300)
        trial.interrupt()
        trial.delete(3301)
        trial.tap(3, 1, 3500)
        trial.delete(3499)
        val results = TouchResults(trial.counts)
        assertEquals(1L, results.metrics(TouchArm.CONTROL, 8).deletes)
        assertEquals(1L, results.metrics(TouchArm.CONTROL).deletes)
        assertEquals(5L, results.metrics(TouchArm.CONTROL).taps)
    }
}

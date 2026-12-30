// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LabsAutoCorrectCountersTest {
    @Test
    fun onlySeparatorAutoCorrectCounts() {
        assertTrue(
            isAutoCorrectEvent(
                LastComposedWord.COMMIT_TYPE_DECIDED_WORD, "helo", "hello", true
            )
        )
        assertFalse(
            isAutoCorrectEvent(
                LastComposedWord.COMMIT_TYPE_DECIDED_WORD, "hello", "hello", true
            )
        )
        assertFalse(
            isAutoCorrectEvent(
                LastComposedWord.COMMIT_TYPE_MANUAL_PICK, "helo", "hello", true
            )
        )
        assertFalse(
            isAutoCorrectEvent(
                LastComposedWord.COMMIT_TYPE_DECIDED_WORD, "helo", "hello", false
            )
        )
        assertFalse(
            isAutoCorrectEvent(
                LastComposedWord.COMMIT_TYPE_DECIDED_WORD, "", "hello", true
            )
        )
    }

    @Test
    fun opinionClassification() {
        assertEquals(AutoCorrectOpinion.NO_OPINION, classifyOpinion(null, "hello"))
        assertEquals(AutoCorrectOpinion.MATCH, classifyOpinion("hello", "hello"))
        assertEquals(AutoCorrectOpinion.MATCH, classifyOpinion("hello", "Hello"))
        assertEquals(AutoCorrectOpinion.DIFFER, classifyOpinion("help", "hello"))
    }

    @Test
    fun delayedRevertUsesTheOriginalFieldAndFinalTapBucket() {
        var corrected = true
        val trial = TouchTrial { corrected }
        trial.start(true, true)
        trial.tap(1, 3, 10)
        trial.tap(7, -2, 20)
        val pending = assertNotNull(trial.commit(true))
        assertNull(trial.commit(true))
        trial.delete(30)
        trial.finish()
        corrected = false
        trial.start(true, true)
        trial.tap(1, 4, 40)
        trial.settle(pending, reverted = true)
        trial.settle(assertNotNull(trial.commit(true)), reverted = false)
        val results = TouchResults(trial.counts)
        assertEquals(TouchMetrics(1, -2, 0, 1, 1), results.metrics(TouchArm.CORRECTED, 7))
        assertEquals(TouchMetrics(1, 3, 0, 0, 0), results.metrics(TouchArm.CORRECTED, 1))
        assertEquals(TouchMetrics(1, 4, 0, 1, 0), results.metrics(TouchArm.CONTROL))
    }

    @Test
    fun normalCommitAndResetDiscardPendingAttribution() {
        val trial = TouchTrial { true }
        trial.start(true, true)
        trial.tap(0, 5, 10)
        assertNull(trial.commit(false))
        assertNull(trial.commit(true))
        trial.tap(1, 2, 20)
        val pending = assertNotNull(trial.commit(true))
        trial.reset()
        trial.settle(pending, reverted = true)
        assertTrue(trial.counts.all { it == 0L })
        assertEquals(TouchArm.CORRECTED, trial.arm)
    }
}

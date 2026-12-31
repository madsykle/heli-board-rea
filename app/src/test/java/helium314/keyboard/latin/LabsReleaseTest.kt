// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabsReleaseTest {
    @Test
    fun disabledAndStoppedFieldsDoNotCount() {
        val trial = ReleaseTrial { true }
        assertEquals(0L, trial.release(10))
        trial.press(true, 11)
        assertFalse(trial.dirty)
        trial.field(false)
        val token = trial.release(12)
        trial.stop(true)
        assertFalse(trial.finish(token, true))
        trial.press(true, 14)
        assertEquals(1L, trial.totals[ReleaseMetric.INTERRUPTED.ordinal])
        assertEquals(0L, trial.totals[ReleaseMetric.FADE_DELETE.ordinal])
        assertEquals(0L, trial.release(15))
    }

    @Test
    fun interruptingAndReusingRejectsOldEndCallbacks() {
        val trial = ReleaseTrial { true }
        trial.field(false)
        val first = trial.release(10)
        val second = trial.release(11)
        assertFalse(trial.finish(first, true))
        assertTrue(trial.finish(second, false))
        val third = trial.release(12)
        assertFalse(trial.finish(second, false))
        assertTrue(trial.finish(third, true))
        assertFalse(trial.finish(third, true))
        assertEquals(3L, trial.totals[ReleaseMetric.FADE.ordinal])
        assertEquals(2L, trial.totals[ReleaseMetric.INTERRUPTED.ordinal])
        assertEquals(1L, trial.totals[ReleaseMetric.FINISHED.ordinal])
    }

    @Test
    fun assignmentSurvivesRestartAndQuickDeleteUsesOnlyTheFirstPress() {
        var tosses = 0
        val trial = ReleaseTrial { ++tosses % 2 == 0 }
        trial.field(false)
        assertEquals(0L, trial.release(10))
        trial.press(true, 1510)
        trial.press(true, 1510)
        trial.stop(false)
        trial.field(true)
        assertEquals(0L, trial.release(1600))
        trial.press(false, 1601)
        trial.press(true, 1602)
        assertEquals(1, tosses)
        trial.field(false)
        assertTrue(trial.release(1700) > 0)
        trial.press(true, 3201)
        trial.release(3300)
        trial.press(true, 3301)
        assertEquals(2, tosses)
        assertEquals(2L, trial.totals[ReleaseMetric.INSTANT.ordinal])
        assertEquals(2L, trial.totals[ReleaseMetric.FADE.ordinal])
        assertEquals(1L, trial.totals[ReleaseMetric.INSTANT_DELETE.ordinal])
        assertEquals(1L, trial.totals[ReleaseMetric.FADE_DELETE.ordinal])
    }
}

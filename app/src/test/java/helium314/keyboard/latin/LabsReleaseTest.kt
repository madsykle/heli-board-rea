// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import helium314.keyboard.keyboard.internal.clearPreviewViews
import java.util.ArrayDeque
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabsReleaseTest {
    @Test
    fun hidingRecyclesEachBalloonOnceAndDetachingDropsEveryReference() {
        val first = Any()
        val second = Any()
        val released = Any()
        val pool = ArrayDeque<Any>().apply { add(released) }
        val showing = linkedMapOf(1 to first, 2 to second)
        val resets = mutableListOf<Any>()

        repeat(2) {
            clearPreviewViews(showing, pool, detached = false) { resets.add(it) }
        }
        assertTrue(showing.isEmpty())
        assertEquals(listOf(first, second), resets)
        assertEquals(listOf(released, first, second), pool.toList())

        // One reused balloon is visible again when the placer removes all its children.
        showing[3] = pool.removeFirst()
        clearPreviewViews(showing, pool, detached = true) { resets.add(it) }
        assertEquals(listOf(first, second, released), resets)
        assertTrue(showing.isEmpty())
        assertTrue(pool.isEmpty())
    }

    @Test
    fun detachingAfterAReleaseAlsoEmptiesAnIdlePool() {
        val pool = ArrayDeque<Any>().apply { add(Any()) }
        clearPreviewViews(mutableMapOf<Int, Any>(), pool, detached = true) {
            error("An idle preview has already been reset")
        }
        assertTrue(pool.isEmpty())
    }

    @Test
    fun togglingSystemMotionDropsPendingDeleteAndKeepsTheFieldAssignment() {
        for (fade in listOf(false, true)) {
            var tosses = 0
            val trial = ReleaseTrial { tosses++; fade }
            trial.field(false)
            val old = trial.release(100)
            trial.interruptMotion()
            trial.interruptMotion()
            assertFalse(trial.finish(old, true))
            trial.press(true, 150)
            assertEquals(0L, trial.totals[ReleaseMetric.INSTANT_DELETE.ordinal])
            assertEquals(0L, trial.totals[ReleaseMetric.FADE_DELETE.ordinal])
            assertEquals(if (fade) 1L else 0L, trial.totals[ReleaseMetric.INTERRUPTED.ordinal])
            assertTrue(trial.active)
            assertEquals(fade, trial.release(200) != 0L)
            assertEquals(1, tosses)
        }
    }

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

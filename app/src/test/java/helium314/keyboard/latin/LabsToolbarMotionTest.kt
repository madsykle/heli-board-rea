// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabsToolbarMotionTest {
    @Test
    fun inactiveAndLateFramesDoNotCount() {
        val trial = ToolbarMotionTrial { true }
        assertEquals(0L, trial.begin(1))
        assertFalse(trial.dirty)
        trial.field(false)
        val token = trial.begin(100)
        trial.stop(true)
        trial.complete(token)
        trial.drawn(token, 200)
        trial.stop(true)
        assertEquals(1L, trial.counts[true, ToolbarMetric.MISSED])
        assertEquals(1L, trial.counts[true, ToolbarMetric.INTERRUPTED])
        assertEquals(0L, trial.counts[true, ToolbarMetric.DRAWN])
        assertEquals(0L, trial.counts[true, ToolbarMetric.COMPLETED])
    }

    @Test
    fun aRapidReverseCannotFinishOrMeasureTheNewRow() {
        val trial = ToolbarMotionTrial { true }
        trial.field(false)
        val old = trial.begin(100)
        val current = trial.begin(200)
        trial.cancel(old)
        trial.complete(old)
        trial.drawn(old, 500)
        trial.drawn(current, 100)
        trial.drawn(current, 10200)
        trial.drawn(current, 12200)
        trial.complete(current)
        trial.complete(current)
        trial.cancel(current)
        fun n(metric: ToolbarMetric) = trial.counts[true, metric]
        assertEquals(2L, n(ToolbarMetric.TAPS))
        assertEquals(1L, n(ToolbarMetric.MISSED))
        assertEquals(1L, n(ToolbarMetric.INTERRUPTED))
        assertEquals(1L, n(ToolbarMetric.DRAWN))
        assertEquals(10L, n(ToolbarMetric.DRAW_US))
        assertEquals(1L, n(ToolbarMetric.COMPLETED))
    }

    @Test
    fun instantRowsHaveNoAnimatorAndRestartKeepsTheArm() {
        var tosses = 0
        val trial = ToolbarMotionTrial { ++tosses % 2 == 0 }
        trial.field(false)
        val first = trial.begin(100)
        trial.drawn(first, 20100)
        trial.complete(first)
        trial.stop(false)
        trial.field(true)
        assertFalse(trial.reveal)
        assertEquals(1, tosses)
        assertEquals(20L, trial.counts[false, ToolbarMetric.DRAW_US])
        assertEquals(0L, trial.counts[false, ToolbarMetric.INTERRUPTED])
        assertEquals(0L, trial.counts[false, ToolbarMetric.COMPLETED])
        trial.stop(true)
        trial.field(true)
        assertTrue(trial.reveal)
        assertEquals(2, tosses)
    }
}

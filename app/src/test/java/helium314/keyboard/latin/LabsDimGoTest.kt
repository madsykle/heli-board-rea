// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabsDimGoTest {
    @Test
    fun zeroCursorDoesNotProveAnEmptyField() {
        assertTrue(goProbeAllowed(0, 0, -1, -1))
        assertFalse(goProbeAllowed(0, 2, -1, -1))
        assertFalse(goProbeAllowed(-1, -1, -1, -1))
        assertFalse(goProbeAllowed(0, 0, 0, 0))
        assertFalse(goProbeAllowed(1, 1, -1, -1))
        assertFalse(emptyGoResult(null, 0))
        assertFalse(emptyGoResult(0, null))
        assertFalse(emptyGoResult(0, 1))
        assertFalse(emptyGoResult(1, 0))
        assertTrue(emptyGoResult(0, 0))
    }

    @Test
    fun staleResultsCannotDimAfterTypingOrAcrossFields() {
        val trial = DimGoTrial { true }
        trial.field(false)
        val token = trial.generation
        trial.edit(false)
        trial.result(token, true)
        assertFalse(trial.draw())
        val next = trial.generation
        trial.stop(true)
        trial.field(false)
        trial.result(next, true)
        assertFalse(trial.draw())
        trial.result(trial.generation, false)
        assertFalse(trial.draw())
        trial.result(trial.generation, true)
        assertTrue(trial.draw())
        trial.stop(true)
        assertFalse(trial.draw())
    }

    @Test
    fun compareOnlyExposedEmptyStatesAndKeepTheFieldAssignment() {
        var tosses = 0
        val trial = DimGoTrial { ++tosses == 1 }
        trial.field(false)
        trial.result(trial.generation, true)
        repeat(4) { assertTrue(trial.draw()) }
        trial.edit(true)
        trial.hideAndRestart()
        assertEquals(1, tosses)
        trial.edit(true)
        assertEquals(1L, trial.counts[true, GoMetric.FIELDS])
        assertEquals(1L, trial.counts[true, GoMetric.SHOWN])
        assertEquals(1L, trial.counts[true, GoMetric.EMPTY_PRESSES])
        assertEquals(2L, trial.counts[true, GoMetric.PRESSES])
        trial.field(false)
        trial.result(trial.generation, true)
        assertFalse(trial.draw())
        trial.edit(false)
        assertEquals(1L, trial.counts[false, GoMetric.SHOWN])
        assertEquals(0L, trial.counts[false, GoMetric.EMPTY_PRESSES])
    }

    private fun DimGoTrial.hideAndRestart() {
        stop(false)
        field(true)
    }
}

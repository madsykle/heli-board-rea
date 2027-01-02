// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabsSpaceTrackpadTest {
    @Test
    fun smallWobbleKeepsProgressAndDeliberateTurnLosesNoDistance() {
        val steps = LabsTrackpadSteps(22, 55, 1_000_000f)
        steps.addSteady(21, 0)
        steps.addSteady(0, 3)
        steps.addSteady(0, 0)
        assertEquals(1, steps.addSteady(1, 0).horizontal)
        steps.addSteady(0, -2)
        steps.addSteady(0, -2)
        assertEquals(-1, steps.addSteady(0, -51).vertical)
        steps.reset()
        steps.addSteady(2, 0)
        assertEquals(1, steps.addSteady(20, 0).horizontal)
        steps.reset()
        steps.add(21, 0)
        steps.add(0, 1)
        assertEquals(0, steps.add(1, 0).horizontal)
    }

    @Test
    fun trackpadTrialsKeepIndependentFieldArmsAndCountOncePerHold() {
        var tosses = 0
        val trial = TrackpadTrial { ++tosses == 1 }
        val mask = TrackpadOption.STEADY.bit or TrackpadOption.CUE.bit
        trial.field(mask, false)
        trial.begin()
        trial.begin()
        assertTrue(trial.uses(TrackpadOption.STEADY))
        assertFalse(trial.uses(TrackpadOption.CUE))
        trial.step(0, 0)
        trial.step(2, 0)
        trial.step(-1, 0)
        trial.step(1, 0)
        trial.end()
        trial.field(mask, true)
        trial.begin()
        trial.end()
        assertEquals(2, tosses)
        assertEquals(listOf(2L, 1L, 1L), trial.totals.slice(3..5))
        assertEquals(listOf(2L, 1L, 1L), trial.totals.slice(6..8))
        trial.field(0, false)
        trial.begin()
        trial.step(0, 1)
        assertEquals(8L, trial.totals.sum())
    }

    @Test
    fun labelFadeFollowsTheHoldAndHasIndependentCounters() {
        for (fade in listOf(false, true)) {
            val trial = TrackpadTrial { fade }
            val option = TrackpadOption.FADE
            trial.field(option.bit, false)
            assertFalse(trial.uses(option))
            trial.begin()
            assertEquals(fade, trial.uses(option))
            assertFalse(trial.uses(TrackpadOption.CUE))
            assertFalse(trial.uses(TrackpadOption.STEADY))
            trial.step(1, 0)
            trial.end()
            assertFalse(trial.uses(option))
            assertEquals(0L, trial.totals.take(12).sum())
            val index = if (fade) 15 else 12
            assertEquals(listOf(1L, 1L, 0L), trial.totals.slice(index..index + 2))
        }
    }

    @Test
    fun disabledMotionSkipsBothFadeArmsButKeepsCursorMeasurements() {
        for (arm in listOf(false, true)) {
            val trial = TrackpadTrial { arm }
            trial.field(TrackpadOption.FADE.bit or TrackpadOption.STEADY.bit, false)
            trial.begin(animations = false)
            assertFalse(trial.uses(TrackpadOption.FADE))
            assertEquals(arm, trial.uses(TrackpadOption.STEADY))
            trial.step(2, 0)
            trial.step(-1, 0)
            trial.end()
            assertEquals(3L, trial.totals.take(6).sum())
            assertEquals(0L, trial.totals.drop(12).sum())

            // System animations can be re-enabled without switching fields.
            trial.begin(animations = true)
            assertEquals(arm, trial.uses(TrackpadOption.FADE))
            trial.end()
            assertFalse(trial.uses(TrackpadOption.FADE))
            assertEquals(1L, trial.totals[if (arm) 15 else 12])
        }
    }

    @Test
    fun disabledFadeAloneDoesNotCreateAnObservation() {
        val trial = TrackpadTrial { true }
        trial.field(TrackpadOption.FADE.bit, false)
        trial.begin(animations = false)
        trial.step(1, 0)
        trial.end()
        assertFalse(trial.dirty)
        assertEquals(0L, trial.totals.sum())
    }

    @Test
    fun spaceTimeoutUsesTrackpadOnlyForPopupFreeSpace() {
        assertEquals(350, LabsSpaceTrackpad.spaceTimeout(300, true, false))
        assertEquals(450, LabsSpaceTrackpad.spaceTimeout(300, true, true))
        assertEquals(450, LabsSpaceTrackpad.spaceTimeout(300, false, false))
        assertEquals(600, LabsSpaceTrackpad.spaceTimeout(400, false, true))
    }

    @Test
    fun slopIsCircular() {
        assertTrue(LabsSpaceTrackpad.isWithinSlop(0, 0, 10))
        assertTrue(LabsSpaceTrackpad.isWithinSlop(10, 0, 10))
        assertTrue(LabsSpaceTrackpad.isWithinSlop(6, 8, 10))
        assertFalse(LabsSpaceTrackpad.isWithinSlop(7, 8, 10))
        assertFalse(LabsSpaceTrackpad.isWithinSlop(-11, 0, 10))
    }

    @Test
    fun stepAccumulatorEmitsWholeStepsAndKeepsRemainders() {
        val steps = LabsTrackpadSteps(22, 55, 1_000_000f)
        assertEquals(LabsTrackpadSteps.Steps(0, 0), steps.add(21, 0))
        assertEquals(LabsTrackpadSteps.Steps(1, 0), steps.add(1, 0))
        assertEquals(LabsTrackpadSteps.Steps(-2, 0), steps.add(-44, 0))
        assertEquals(LabsTrackpadSteps.Steps(0, 1), steps.add(0, 55))
    }

    @Test
    fun accelerationShortensTheDistanceToTheNextStep() {
        val steps = LabsTrackpadSteps(22, 55, 50f)
        assertEquals(1, steps.add(22, 0).horizontal)
        assertEquals(2, steps.add(0, 55).vertical)
    }
}

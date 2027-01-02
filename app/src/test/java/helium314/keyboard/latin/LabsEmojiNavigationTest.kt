// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabsEmojiNavigationTest {
    @Test
    fun categoryCentringWaitsForLayoutAndClampsBothEndsAfterResize() {
        assertEquals(null, emojiRailOffset(0, 0, 120, 440))
        assertEquals(null, emojiRailOffset(0, 44, 0, 440))
        assertEquals(0, emojiRailOffset(0, 44, 120, 440))
        assertEquals(138, emojiRailOffset(176, 44, 120, 440))
        assertEquals(320, emojiRailOffset(396, 44, 120, 440))
        assertEquals(0, emojiRailOffset(396, 44, 480, 440))
    }

    @Test
    fun preservesRowsWithExtraActionsMissingSearchOrNarrowMiddle() {
        fun accepts(count: Int = 4, search: Boolean = true, space: Boolean = true,
                    left: Int = 54, right: Int = 306) =
            supportsEmojiNavigation(count, search, space, left, right, 120)
        assertTrue(accepts())
        assertFalse(accepts(count = 5))
        assertFalse(accepts(search = false))
        assertFalse(accepts(space = false))
        assertFalse(accepts(left = 200, right = 100))
        assertFalse(accepts(left = 54, right = 173))
        assertTrue(accepts(left = 54, right = 174))
    }

    @Test
    fun onlyFirstOutcomeIsCountedAndSearchIsNotAbandonment() {
        val trial = GridTrial()
        val totals = trial.totals
        trial.field(false, false)
        trial.search()
        trial.open(100)
        trial.search()
        trial.search()
        trial.pick(700)
        trial.close()
        trial.open(800)
        trial.pick(900)
        trial.search()
        trial.close()
        trial.open(1000)
        trial.stop()
        assertEquals(3L, totals.opened(GridArm.DAILY))
        assertEquals(1L, totals.searches(GridArm.DAILY))
        assertEquals(1L, totals.picked(GridArm.DAILY))
        assertEquals(1L, totals.closedEmpty(GridArm.DAILY))
    }

    @Test
    fun rebindingPreservesAnExistingFadeAndDoesNotRestartItAfterAPick() {
        val trial = GridTrial()
        trial.field(false, false)
        assertEquals(EmojiEntrance.FADE, trial.reveal(100, true))
        assertEquals(EmojiEntrance.KEEP, trial.reveal(140, true))
        trial.pick(610)
        assertEquals(EmojiEntrance.KEEP, trial.reveal(650, true))
        assertEquals(1, trial.totals.medianBin(GridArm.DAILY))
        assertEquals(1L, trial.totals.opened(GridArm.DAILY))
        trial.close()
        trial.close()
        assertEquals(EmojiEntrance.FADE, trial.reveal(700, true))
        assertEquals(EmojiEntrance.INSTANT, trial.reveal(730, false))
        assertEquals(EmojiEntrance.KEEP, trial.reveal(760, true))
        trial.close()
        assertEquals(2L, trial.totals.opened(GridArm.DAILY))
        assertEquals(1L, trial.totals.closedEmpty(GridArm.DAILY))
    }

    @Test
    fun disabledMotionSkipsBothArmsUntilTheNextOpening() {
        for (changed in listOf(false, true)) {
            val trial = GridTrial { changed }
            val arm = if (changed) GridArm.CHANGED else GridArm.ORIGINAL
            assertEquals(EmojiEntrance.INSTANT, trial.reveal(0, true))
            trial.field(true, false)
            assertEquals(EmojiEntrance.INSTANT, trial.reveal(10, false))
            assertEquals(EmojiEntrance.KEEP, trial.reveal(20, true))
            trial.pick(30)
            trial.close()
            assertFalse(trial.dirty)
            assertEquals(if (changed) EmojiEntrance.FADE else EmojiEntrance.INSTANT, trial.reveal(40, true))
            trial.search()
            assertEquals(EmojiEntrance.KEEP, trial.reveal(50, true))
            trial.stop()
            assertEquals(1L, trial.totals.opened(arm))
            assertEquals(1L, trial.totals.searches(arm))
            assertEquals(0L, trial.totals.picked(arm))
            assertEquals(0L, trial.totals.closedEmpty(arm))
        }
    }

    @Test
    fun revealCountsOneOpenAndOutcomeDespiteRepeatedSetupOrClose() {
        var assignments = 0
        val reveal = GridTrial { ++assignments == 1 }
        reveal.field(true, false)
        assertTrue(reveal.open(100))
        assertTrue(reveal.open(300))
        reveal.pick(650)
        reveal.close()
        reveal.close()
        assertEquals(1L, reveal.totals.opened(GridArm.CHANGED))
        assertEquals(1, reveal.totals.medianBin(GridArm.CHANGED))
        assertEquals(0L, reveal.totals.closedEmpty(GridArm.CHANGED))
        reveal.field(true, true)
        assertTrue(reveal.open(700))
        reveal.search()
        reveal.field(true, false)
        assertFalse(reveal.open(900))
        reveal.close()
        assertEquals(1L, reveal.totals.searches(GridArm.CHANGED))
        assertEquals(1L, reveal.totals.closedEmpty(GridArm.ORIGINAL))
        assertEquals(2, assignments)
    }

    @Test
    fun navigationAndGridAssignmentsStayIndependent() {
        val nav = GridTrial { false }
        val grid = GridTrial { true }
        nav.field(true, false)
        grid.field(true, false)
        assertFalse(nav.open(0))
        assertTrue(grid.open(0))
        nav.search()
        grid.close()
        assertEquals(1L, nav.totals.searches(GridArm.ORIGINAL))
        assertEquals(0L, grid.totals.searches(GridArm.CHANGED))
        assertEquals(1L, grid.totals.closedEmpty(GridArm.CHANGED))
    }
}

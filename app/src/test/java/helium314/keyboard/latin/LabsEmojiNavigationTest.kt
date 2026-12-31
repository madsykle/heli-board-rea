// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabsEmojiNavigationTest {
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

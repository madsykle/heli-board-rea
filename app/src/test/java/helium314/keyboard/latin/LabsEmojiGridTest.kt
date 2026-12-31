// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabsEmojiGridTest {
    @Test
    fun portraitOnlyAndNoSpacers() {
        fun eligible(portrait: Boolean = true, split: Boolean = false, spacer: Float = 0f,
                     floating: Boolean = false, oneHanded: Boolean = false, width: Int = 360) =
            emojiGridEligible(portrait, split, spacer, floating, oneHanded, width)
        assertTrue(eligible())
        assertFalse(eligible(portrait = false))
        assertFalse(eligible(split = true))
        assertFalse(eligible(spacer = 0.1f))
        assertFalse(eligible(floating = true))
        assertFalse(eligible(oneHanded = true))
        assertFalse(eligible(width = 319))
    }

    @Test
    fun hitBoxesCoverEveryPixelAndPageIsClamped() {
        for (width in listOf(320, 1043, 1080)) {
            val edges = (0..7).map { EmojiGridGeometry.edge(it, width) }
            val widths = edges.zipWithNext { a, b -> b - a }
            assertEquals(0, edges.first())
            assertEquals(width, edges.last())
            assertTrue(widths.max() - widths.min() <= 1)
        }
        assertEquals(21, 3 * EmojiGridGeometry.COLUMNS)
        assertEquals(0, EmojiGridGeometry.page(-1, 0))
        assertEquals(0, EmojiGridGeometry.page(9, 1))
        assertEquals(2, EmojiGridGeometry.page(9, 3))
        assertEquals(1, EmojiGridGeometry.page(1, 3))
    }

    @Test
    fun firstPickOnlyAndEmptyClosesAreSeparate() {
        val trial = GridTrial()
        assertFalse(trial.open(0))
        trial.field(false, false)
        assertTrue(trial.open(50))
        trial.open(450)
        trial.pick(550)
        trial.pick(1100)
        trial.close()
        trial.open(1200)
        trial.close()
        trial.close()
        val totals = trial.totals
        assertEquals(2L, totals.opened(GridArm.DAILY))
        assertEquals(1L, totals.closedEmpty(GridArm.DAILY))
        assertEquals(1L, totals.picked(GridArm.DAILY))
        assertEquals(1, totals.medianBin(GridArm.DAILY))
        assertEquals(-1, totals.medianBin(GridArm.CHANGED))
    }

    @Test
    fun restartKeepsArmAndFreshFieldsCompareSeparately() {
        var tosses = 0
        val trial = GridTrial { ++tosses % 2 == 0 }
        trial.field(true, false)
        assertFalse(trial.open(0))
        trial.field(true, true)
        assertEquals(1, tosses)
        assertEquals(1L, trial.totals.closedEmpty(GridArm.ORIGINAL))
        trial.field(true, false)
        for (delay in listOf(499L, 1000L, 4000L)) {
            assertTrue(trial.open(100))
            trial.pick(100 + delay)
            trial.close()
        }
        trial.stop()
        assertFalse(trial.open(100))
        assertEquals(2, trial.totals.medianBin(GridArm.CHANGED))
        assertEquals(3L, trial.totals.picked(GridArm.CHANGED))
        assertEquals(0L, trial.totals.opened(GridArm.DAILY))
    }
}

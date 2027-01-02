// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.text.InputType
import android.view.inputmethod.EditorInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class LabsUpstreamTest {
    @Test
    fun glideKeepsHighestRankedObjectAndOrderAfterCasing() {
        val first = "Alpha" to 50
        val list = mutableListOf(first, "alpha" to 40, "beta" to 30, "ALPHA" to 25, "gamma" to 1)
        assertEquals(2, removeGlideDuplicates(list) { it.first.uppercase() })
        assertSame(first, list.first())
        assertEquals(listOf(50, 30, 1), list.map { it.second })
        assertEquals(0, removeGlideDuplicates(list) { it.first })
        assertEquals(0, removeGlideDuplicates(mutableListOf<String>()) { it })
    }

    @Test
    fun recentLimitRestoresEachDeviceAndStorageDefault() {
        for (original in listOf(32, 36, 39)) {
            assertEquals(original, recentLimit(false, original))
            assertEquals(80, recentLimit(true, original))
            assertEquals(original, recentLimit(false, original))
        }
    }

    @Test
    fun glyphFitsWithinExpandedTargetAtDifferentScales() {
        for (width in listOf(24, 60, 81, 127, 180)) {
            val inset = closeInset(width, 60)
            assertTrue(inset >= 0)
            assertTrue(width - 2 * inset in minOf(59, width)..minOf(60, width))
        }
    }

    @Test
    fun splitNeedsBothSwitchesAndOrdinaryLayout() {
        assertTrue(restoreSplit(true, true, false))
        assertFalse(restoreSplit(false, true, false))
        assertFalse(restoreSplit(true, false, false))
        assertFalse(restoreSplit(true, true, true))
    }

    @Test
    fun privacyGateUsesCurrentEditorFlags() {
        val text = InputType.TYPE_CLASS_TEXT
        assertTrue(upstreamEligible(false, false, false, text, 0))
        assertFalse(upstreamEligible(false, false, false, 0, 0))
        assertFalse(upstreamEligible(false, false, true, text, 0))
        assertFalse(upstreamEligible(false, true, false, text, 0))
        assertFalse(upstreamEligible(false, false, false, text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
        assertFalse(upstreamEligible(false, false, false, text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, 0))
        assertFalse(upstreamEligible(true, false, false, text, 0))
    }
}

// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LabsPortsTest {
    private fun step(text: String, steps: Int, clipped: Boolean = false) =
        wordSteps(text, steps, Locale.ENGLISH, clipped)

    @Test fun wordSelectionReversesAndClamps() {
        assertEquals(2, characterTravel("one two  ", -1))
        assertEquals(2, characterTravel("one two  ", 1))
        assertEquals(1, characterTravel("a", -2))
        assertEquals(-5, step("one two  ", -1))
        assertEquals(-9, step("one two  ", -2))
        assertEquals(4, step("one two  ", 1))
        assertEquals(9, step("one two  ", 3))
        assertEquals(0, step("", -1))
        assertEquals(0, step("alpha", 0))
        assertEquals(-3, step("truncated end", -3, true))
        assertEquals(0, step("truncated", -1, true))
        assertEquals(-3, step("one\ntwo", -2))
    }

    @Test fun contractionsAndEmojiStayIntact() {
        for (token in listOf("don't", "part-time", "won’t", "cafe\u0301", "👩🏽‍💻", "🇮🇳")) {
            assertEquals(-token.length, step("a $token", -1))
            assertEquals(token.length + 1, step("$token b", 1))
        }
    }

    @Test fun connectorsOnlyNarrowAroundCursor() {
        fun edges(text: String, cursor: Int) = connectorEdges(text, cursor) { it.toChar() in "'-‘’" }
        assertEquals(1..5, edges("'don't'", 3))
        assertEquals(1..4, edges("‘test’", 5))
        assertEquals(1..4, edges("-test", 3))
        assertNull(edges("'ok'", 4))
        assertNull(edges("''", 1))
        assertNull(edges("part-time", 2))
        assertNull(edges("word'", 3))
    }

    @Test fun caseAndCorrectionGuardsAreConservative() {
        assertTrue(ambiguousCase(true, true))
        assertFalse(ambiguousCase(true, false))
        assertFalse(ambiguousCase(false, true))
        assertFalse(protectHistory(120))
        assertTrue(protectHistory(121))
    }

    @Test fun extraResultsKeepPrimaryOrderAndLimit() {
        val base = listOf(2, 1)
        assertEquals(listOf(2, 1, 3), supplement(base, listOf(1, 3, 3, 4), 3) { it.toString() })
        assertEquals(base, supplement(base, listOf(4), 2) { it.toString() })
        assertEquals(listOf(3), supplement(emptyList(), listOf(3, 3), 5) { it.toString() })
        assertTrue(regionalPair("🇦🇦"))
        assertFalse(regionalPair("🇦"))
        assertFalse(regionalPair("🇦🇦🇦"))
        assertFalse(regionalPair("🇦😀"))
    }
}

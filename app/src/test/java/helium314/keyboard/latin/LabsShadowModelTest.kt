// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import java.io.StringReader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LabsShadowModelTest {
    @Test
    fun dailyOrderCountsStayOutOfRandomizedComparisons() {
        val old = LabsSuggestionOrder.Stats(List(12) { 7 })
        val daily = old.record(1, on = true, compare = false, first = true, any = true)
        assertEquals(0, daily.randomized.sum())
        assertEquals(8, daily[LabsSuggestionOrder.Metric.ON_P1_FIRST])
        val ab = daily.record(2, on = true, compare = true, first = false, any = true)
            .record(2, on = false, compare = true, first = false, any = false)
            .record(1, on = false, compare = true, first = true, any = true)
        assertEquals(listOf(1, 1, 1, 1, 0, 0, 0, 0, 0, 1, 0, 1), ab.randomized)
        assertEquals(8, ab[LabsSuggestionOrder.Metric.ON_P2_ANY])
        assertEquals(7, ab[LabsSuggestionOrder.Metric.ON_P2_FIRST])
        assertEquals(0, old.randomized.sum())
        assertEquals(0, LabsSuggestionOrder.Stats().randomized.sum())
    }

    private val sample = """
        v1
        #U
        a	10
        ab	5
        abc	4
        b	3
        #B
        <s>	a	5
        a	ab	4
        ab	c	3
        #T
        <s>	a	b	4
        a	b	abc	3
        #END	100	0.75
    """.trimIndent() + "\n"

    @Test
    fun parsesAndPredictsWithBigramBackoff() {
        val parsed = assertNotNull(
            ShadowModelParser.parse(StringReader(sample).buffered())
        )
        assertEquals(14, parsed.lineCount)
        assertEquals(100L, parsed.model.totalTokens)
        assertEquals("ab", parsed.model.predict("a", listOf("a")))
    }

    @Test
    fun parsesAndPredictsWithTrigramContext() {
        val parsed = assertNotNull(
            ShadowModelParser.parse(StringReader(sample).buffered())
        )
        assertEquals("abc", parsed.model.predict("a", listOf("a", "b")))
    }

    @Test
    fun predictsWithPrefixLongerThanTheIndexKeys() {
        val parsed = assertNotNull(
            ShadowModelParser.parse(StringReader(sample).buffered())
        )
        assertEquals("abc", parsed.model.predict("abc", listOf("a", "b")))
        assertNull(parsed.model.predict("abd", listOf("a", "b")))
    }

    @Test
    fun ignoresContextsWithoutAPreviousWord() {
        val parsed = assertNotNull(
            ShadowModelParser.parse(StringReader(sample).buffered())
        )
        assertNull(parsed.model.predict("a", emptyList()))
    }

    @Test
    fun rejectsWrongHeader() {
        assertNull(
            ShadowModelParser.parse(
                StringReader(sample.replaceFirst("v1", "v2")).buffered()
            )
        )
    }

    @Test
    fun rejectsMissingEndLine() {
        assertNull(
            ShadowModelParser.parse(
                StringReader(sample.substringBefore("#END")).buffered()
            )
        )
    }

    @Test
    fun rejectsTrailingData() {
        assertNull(
            ShadowModelParser.parse(
                StringReader(sample + "a\t1\n").buffered()
            )
        )
    }
}

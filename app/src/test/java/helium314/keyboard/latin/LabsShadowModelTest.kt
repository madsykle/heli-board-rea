// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import java.io.StringReader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LabsShadowModelTest {
    @Test
    fun learningIsLimitedToOrdinaryPersonalisedText() {
        val text = android.text.InputType.TYPE_CLASS_TEXT
        assertEquals(true, learningField(text, 0, true, false))
        assertEquals(true, learningField(text or android.text.InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE, 0, true, false))
        for (variation in listOf(android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD,
            android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            android.text.InputType.TYPE_TEXT_VARIATION_URI,
            android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            android.text.InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE)) {
            assertEquals(false, learningField(text or variation, 0, true, false))
        }
        assertEquals(false, learningField(android.text.InputType.TYPE_CLASS_NUMBER, 0, true, false))
        assertEquals(false, learningField(text, android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING, true, false))
        assertEquals(false, learningField(text, 0, true, true))
        assertEquals(false, learningField(text, 0, false, false))
        assertEquals(false, applyLearning(true, LabsSuggestionOrder.MODE_AB))
        assertEquals(false, applyLearning(false, LabsSuggestionOrder.MODE_ON))
        assertEquals(false, applyLearning(true, LabsSuggestionOrder.MODE_OFF))
        assertEquals(true, applyLearning(true, LabsSuggestionOrder.MODE_ON))
    }

    @Test
    fun trainingRequiresAnExactTypedCommitAndSafeSeparator() {
        val typed = LastComposedWord.COMMIT_TYPE_USER_TYPED_WORD
        assertEquals("orbit", learningWord("Orbit", "Orbit", typed, " "))
        assertEquals("orbit", learningWord("orbit", "orbit", LastComposedWord.COMMIT_TYPE_DECIDED_WORD, "."))
        assertNull(learningWord("orbit", "orbit", LastComposedWord.COMMIT_TYPE_MANUAL_PICK, " "))
        assertNull(learningWord("orbit", "orbit", LastComposedWord.COMMIT_TYPE_CANCEL_AUTO_CORRECT, " "))
        assertNull(learningWord("orbt", "orbit", typed, " "))
        for (word in listOf("a", "9am", "ab_cd", "ABCD", "a".repeat(25)))
            assertNull(learningWord(word, word, typed, " "))
        for (sep in listOf(null, "", "@", "://", "/")) assertNull(learningWord("orbit", "orbit", typed, sep))
    }

    @Test
    fun frequentWordsNeedTwoLettersAndRepeatingPairsCanOverrideThem() {
        val model = AdaptiveVocabulary()
        repeat(3) { model.learn(null, "orbit") }
        val first = model.index()
        assertNull(first.predict(null, "or"))
        model.learn(null, "orbit")
        assertNull(first.predict(null, "or"))
        assertEquals("orbit", model.index().predict(null, "or"))
        assertNull(model.index().predict(null, "o"))
        assertNull(model.index().predict(null, "orbit"))
        model.learn(null, "blue")
        model.learn("blue", "orchid")
        assertEquals("orbit", model.index().predict("blue", "or"))
        model.learn("blue", "orchid")
        assertEquals("orchid", model.index().predict("blue", "o"))
        assertEquals("orchid", model.index().predict("blue", "or"))
        assertEquals("orbit", model.index().predict(null, "or"))
        model.forget("orchid")
        assertEquals(0, model.stats.phrases)
        assertNull(model.index().predict("blue", "o"))
    }

    @Test
    fun evictingAWordAlsoRemovesEveryAssociatedPair() {
        val model = AdaptiveVocabulary(limit = 2)
        model.learn(null, "blue")
        repeat(2) { model.learn("blue", "orchid") }
        model.learn("orchid", "lilac")
        assertEquals(2, model.stats.vocabulary)
        assertEquals(1, model.stats.phrases)
        assertNull(model.index().predict("blue", "o"))
        model.forget("orchid")
        assertEquals(0, model.stats.phrases)
    }

    @Test
    fun learningRoundTripKeepsSeparateHitCountsAndRejectsPartialFiles() {
        val model = AdaptiveVocabulary()
        model.learn(null, "blue")
        repeat(2) { model.learn("blue", "orchid") }
        model.score("orchid", "orbit", "orchid")
        model.score("blue", "blue", null)
        model.score("orbit", "orbit", "orchid")
        val bytes = java.io.ByteArrayOutputStream()
        java.io.DataOutputStream(bytes).use { model.write(it) }
        fun reload(data: ByteArray) = AdaptiveVocabulary.read(java.io.DataInputStream(data.inputStream()))
        val copy = reload(bytes.toByteArray())
        assertEquals(LearningStats(2, 1, 3, 2, 2, 2), copy.stats)
        assertEquals("orchid", copy.index().predict("blue", "o"))
        kotlin.test.assertFails { reload(bytes.toByteArray().dropLast(2).toByteArray()) }
        kotlin.test.assertFails { reload(bytes.toByteArray() + byteArrayOf(1)) }
    }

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

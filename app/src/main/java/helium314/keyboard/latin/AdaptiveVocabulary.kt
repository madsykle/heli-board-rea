// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.text.InputType
import android.view.inputmethod.EditorInfo
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.Locale

internal fun applyLearning(active: Boolean, mode: String) = active && mode == LabsSuggestionOrder.MODE_ON

internal fun learningField(input: Int, options: Int, personal: Boolean, incognito: Boolean): Boolean {
    if (!personal || incognito || input and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT ||
        input and (InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE) != 0 ||
        options and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0) return false
    return when (input and InputType.TYPE_MASK_VARIATION) {
        InputType.TYPE_TEXT_VARIATION_NORMAL, InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE,
        InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE, InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT -> true
        else -> false
    }
}

internal fun learningWord(typed: String, committed: String, type: Int, separator: String?): String? {
    if (type != LastComposedWord.COMMIT_TYPE_USER_TYPED_WORD &&
        type != LastComposedWord.COMMIT_TYPE_DECIDED_WORD) return null
    if (typed != committed || typed.length !in 2..24 || separator == null ||
        separator.length != 1 || separator[0] !in " .,!?;\n") return null
    if (typed.any { !it.isLetter() } || typed.drop(1).any { it.isUpperCase() }) return null
    return typed.lowercase(Locale.ROOT).takeIf { it.length <= 24 && it.all(Char::isLetter) }
}

internal data class LearningStats(
    val vocabulary: Int = 0, val phrases: Int = 0, val evaluated: Int = 0,
    val baseline: Int = 0, val adaptive: Int = 0, val changed: Int = 0,
    val error: Boolean = false,
) {
    fun compare(answer: String, original: String, learned: String?) = copy(
        evaluated = evaluated + 1,
        baseline = baseline + if (original == answer) 1 else 0,
        adaptive = adaptive + if ((learned ?: original) == answer) 1 else 0,
        changed = changed + if (learned != null && learned != original) 1 else 0,
    )
}

/** Owned by one background executor. The suggestion thread gets a read-only prefix index. */
internal class AdaptiveVocabulary(private val limit: Int = 2048) {
    private val words = LinkedHashMap<String, Int>()
    private val pairs = LinkedHashMap<Pair<String, String>, Int>()
    var stats = LearningStats()
        private set

    private fun <T> bump(table: LinkedHashMap<T, Int>, key: T, capacity: Int): T? {
        val count = table.remove(key) ?: 0
        table[key] = (count + 1).coerceAtMost(255)
        if (table.size <= capacity) return null
        val oldest = table.keys.first()
        table.remove(oldest)
        return oldest
    }

    fun learn(previous: String?, word: String) {
        bump(words, word, limit)?.let { evicted ->
            pairs.keys.removeAll { it.first == evicted || it.second == evicted }
        }
        if (previous != null && previous in words) bump(pairs, previous to word, limit * 2)
        stats = stats.copy(vocabulary = words.size, phrases = pairs.size)
    }

    fun forget(word: String) {
        words.remove(word)
        pairs.keys.removeAll { it.first == word || it.second == word }
        stats = stats.copy(vocabulary = words.size, phrases = pairs.size)
    }

    fun score(answer: String, baseline: String, adaptive: String?) {
        stats = stats.compare(answer, baseline, adaptive)
    }

    // Newer entries win ties. A repeated pair is stronger than global frequency.
    fun index(): LearningIndex {
        val byPrefix = HashMap<String, MutableMap<String, Int>>()
        val byContext = HashMap<String, MutableMap<String, Int>>()
        for ((word, count) in words) if (count >= 4) {
            byPrefix.getOrPut(word.take(2)) { linkedMapOf() }[word] = count
        }
        for ((pair, count) in pairs) if (count >= 2) {
            byContext.getOrPut(pair.first) { linkedMapOf() }[pair.second] = count
        }
        return LearningIndex(byPrefix, byContext)
    }

    fun write(out: DataOutputStream) {
        out.writeInt(1)
        out.writeInt(words.size)
        for ((word, count) in words) { out.writeUTF(word); out.writeInt(count) }
        out.writeInt(pairs.size)
        for ((pair, count) in pairs) {
            out.writeUTF(pair.first)
            out.writeUTF(pair.second)
            out.writeInt(count)
        }
        out.writeInt(stats.evaluated)
        out.writeInt(stats.baseline)
        out.writeInt(stats.adaptive)
        out.writeInt(stats.changed)
    }

    companion object {
        fun read(input: DataInputStream): AdaptiveVocabulary = AdaptiveVocabulary().apply {
            fun count(max: Int) = input.readInt().also { require(it in 0..max) }
            fun word() = input.readUTF().also { w ->
                require(w.length in 2..24 && w.all(Char::isLetter) && w == w.lowercase(Locale.ROOT))
            }
            require(input.readInt() == 1)
            repeat(count(limit)) { words[word()] = count(255).also { require(it > 0) } }
            repeat(count(limit * 2)) {
                val pair = word() to word()
                require(pair.first in words && pair.second in words)
                pairs[pair] = count(255).also { require(it > 0) }
            }
            val n = count(Int.MAX_VALUE)
            stats = LearningStats(words.size, pairs.size, n, count(n), count(n), count(n))
            require(input.read() == -1)
        }
    }
}

internal class LearningIndex(
    private val frequent: Map<String, Map<String, Int>>,
    private val phrases: Map<String, Map<String, Int>>,
) {
    fun predict(previous: String?, prefix: String): String? {
        if (prefix.isEmpty() || prefix.length >= 24) return null
        fun best(options: Map<String, Int>?): String? {
            var result: String? = null
            var score = 0
            if (options != null) for ((word, count) in options) {
                if (word.length > prefix.length && count >= score && word.startsWith(prefix)) {
                    result = word
                    score = count
                }
            }
            return result
        }
        return best(phrases[previous]) ?: if (prefix.length >= 2) best(frequent[prefix.take(2)]) else null
    }
}

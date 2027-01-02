// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.SharedPreferences
import android.view.inputmethod.EditorInfo
import helium314.keyboard.latin.settings.SettingsValues
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/** Aggregate comparisons for this process only. Never retain an editor or its contents. */
enum class Port(val key: String, val title: Int, val hint: Int) {
    PANELS("labs_lazy_panels", R.string.port_panels, R.string.port_panels_hint),
    WORDS("labs_word_swipe", R.string.port_words, R.string.port_words_hint),
    HISTORY("labs_careful_history", R.string.port_history, R.string.port_history_hint),
    EDGES("labs_word_edges", R.string.port_edges, R.string.port_edges_hint),
    EMOJI("labs_extra_emoji", R.string.port_emoji, R.string.port_emoji_hint),
    REFRESH("labs_refresh_user", R.string.port_refresh, R.string.port_refresh_hint);

    @Volatile var enabled = false
        private set
    private val totals = Array(6) { AtomicLong() }
    @JvmOverloads fun add(index: Int, amount: Int = 1) { totals[index].addAndGet(amount.toLong()) }
    fun recordTime(index: Int, nanos: Long) {
        totals[index + 1].addAndGet(nanos.coerceAtLeast(0) / 1000)
        totals[index].incrementAndGet()
    }
    operator fun get(index: Int) = totals[index].get()
    fun meanMillis(index: Int) = (get(index + 1) / get(index).coerceAtLeast(1) + 500) / 1000

    companion object {
        internal fun field(prefs: SharedPreferences) {
            for (port in entries) port.enabled = prefs.getBoolean(port.key, false)
        }

        internal fun endField(): Boolean {
            val active = entries.any { it.enabled }
            for (port in entries) port.enabled = false
            return active
        }

        // Android can request the input view before onStartInputView. Validate the actual editor.
        @JvmStatic fun inflation(prefs: SharedPreferences, settings: SettingsValues?, editor: EditorInfo?): Int {
            if (BuildConfig.BUILD_TYPE != "labs" || editor == null || settings == null ||
                !upstreamEligible(settings.mIncognitoModeEnabled, settings.mInputAttributes.mIsPasswordField,
                    settings.mInputAttributes.mNoLearning, editor.inputType, editor.imeOptions) ||
                !prefs.getBoolean(PANELS.key, false)) return -1
            return if (Random.nextBoolean()) 2 else 0
        }

        @JvmStatic fun elapsed(index: Int, startNanos: Long) {
            PANELS.recordTime(index, System.nanoTime() - startNanos)
        }
    }
}

// User history already treats frequencies over 120 as repeated use when adding personal words.
internal fun protectHistory(frequency: Int) = frequency > 120

internal fun ambiguousCase(exactValid: Boolean, lowerValid: Boolean) = exactValid && lowerValid

/** Coordinates are relative to the candidate, and must still contain the cursor. */
internal fun connectorEdges(word: CharSequence, cursor: Int, connector: (Int) -> Boolean): IntRange? {
    if (word.length < 2 || !connector(Character.codePointAt(word, 0))) return null
    val first = Character.codePointAt(word, 0)
    val start = Character.charCount(first)
    val last = Character.codePointBefore(word, word.length)
    val end = if (last == first || first == 0x2018 && last == 0x2019)
        word.length - Character.charCount(last) else word.length
    if (cursor !in start..end || start >= end || !Character.isLetter(Character.codePointAt(word, start))) return null
    return start until end
}

internal fun regionalPair(value: CharSequence) = value.length == 4 &&
    Character.codePointAt(value, 0) in 0x1F1E6..0x1F1FF &&
    Character.codePointAt(value, 2) in 0x1F1E6..0x1F1FF

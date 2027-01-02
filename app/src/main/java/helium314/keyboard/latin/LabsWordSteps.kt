// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import java.text.BreakIterator
import java.util.Locale

/** A positive step releases the leftmost chunk of the selection, including its following spaces.
 * Negative steps select from the right. Do not cross line breaks or a truncated left edge. */
internal fun wordSteps(text: String, steps: Int, locale: Locale, truncated: Boolean): Int {
    if (steps == 0 || text.isEmpty()) return 0
    val forward = steps > 0
    val words = BreakIterator.getWordInstance(locale).apply { setText(text) }
    val chars = BreakIterator.getCharacterInstance(locale).apply { setText(text) }
    fun safe(i: Int): Boolean {
        if (i == 0 || i == text.length) return true
        val l = text.codePointBefore(i)
        val r = text.codePointAt(i)
        if (l == 0x200D || r == 0x200D || r in 0x1F3FB..0x1F3FF || r == 0xFE0F) return false
        if (l in 0x1F1E6..0x1F1FF && r in 0x1F1E6..0x1F1FF) {
            // Consecutive flags are pairs, not a single unbounded grapheme.
            var start = i
            while (start > 0 && text.codePointBefore(start) in 0x1F1E6..0x1F1FF) start -= 2
            return (i - start) % 4 == 0
        }
        if (text[i] in "'’-‐" && i + 1 < text.length &&
            Character.isLetter(l) && Character.isLetter(text.codePointAt(i + 1))) return false
        if (text[i - 1] in "'’-‐" && i > 1 &&
            Character.isLetter(text.codePointBefore(i - 1)) && Character.isLetter(r)) return false
        return chars.isBoundary(i)
    }
    var offset = if (forward) 0 else text.length
    repeat(kotlin.math.abs(steps.coerceIn(-32, 32))) {
        var next = offset
        if (!forward) while (next > 0 && text[next - 1] in " \t") next--
        if (if (forward) next < text.length else next > 0) {
            do {
                next = if (forward) words.following(next) else words.preceding(next)
                if (next == BreakIterator.DONE) return if (forward) offset else offset - text.length
            } while (!safe(next))
        }
        if (forward) while (next < text.length && text[next] in " \t") next++
        if (!forward && next == 0 && truncated) return offset - text.length
        for (i in minOf(next, offset) until maxOf(next, offset))
            if (text[i] == '\n' || text[i] == '\r') return if (forward) offset else offset - text.length
        offset = next
    }
    return if (forward) offset else offset - text.length
}

/** Same character travel as the original slider. This iterator never outlives the gesture step. */
internal fun characterTravel(text: String, steps: Int): Int {
    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(text) }
    if (steps < 0) iterator.last()
    repeat(kotlin.math.abs(steps.coerceIn(-32, 32)) * 2) {
        val index = if (steps < 0) iterator.previous() else iterator.next()
        if (index == BreakIterator.DONE) return text.length
    }
    return if (steps < 0) text.length - iterator.current() else iterator.current()
}

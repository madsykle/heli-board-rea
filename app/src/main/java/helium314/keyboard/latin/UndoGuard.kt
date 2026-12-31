// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

/** Main-thread, one-shot permission for a specific cursor position. No editor text is retained. */
internal class UndoGuard {
    private var generation = 0L
    private var expectedCursor = -1
    private var armedAt = 0L

    fun arm(cursor: Int, now: Long): Long {
        generation++
        expectedCursor = cursor
        armedAt = now
        return generation
    }

    fun cancel() {
        expectedCursor = -1
    }

    fun valid(token: Long, start: Int, end: Int, now: Long): Boolean {
        // A late callback from a previous chip must leave the current chip alone.
        if (token != generation || expectedCursor < 0) return false
        if (start != expectedCursor || end != start || now - armedAt !in 0L until 5_000L) {
            cancel()
            return false
        }
        return true
    }

    fun consume(token: Long, start: Int, end: Int, now: Long): Boolean {
        if (!valid(token, start, end, now)) return false
        cancel()
        return true
    }
}

/** Compare the exact UTF-16 window returned by the editor without building a second string. */
internal fun matchesUndoSuffix(actual: CharSequence?, committed: CharSequence, separator: String): Boolean {
    if (actual == null || committed.isEmpty()) return false
    val oneCodePoint = when (separator.length) {
        1 -> !separator[0].isSurrogate()
        2 -> Character.isSurrogatePair(separator[0], separator[1])
        else -> false
    }
    return oneCodePoint && actual.length - separator.length == committed.length &&
        actual.regionMatches(0, committed, 0, committed.length) &&
        actual.regionMatches(committed.length, separator, 0, separator.length)
}

/** A failed or unsupported selection must never turn into an insertion or a blind deletion. */
internal inline fun replaceUndoSelection(
    start: Int, cursor: Int,
    select: (Int, Int) -> Boolean,
    selectedMatches: () -> Boolean,
    consume: () -> Boolean,
    commit: () -> Boolean,
): Boolean {
    if (start < 0 || start >= cursor || !select(start, cursor)) return false
    var accepted = false
    try {
        if (!selectedMatches() || !consume()) return false
        accepted = commit()
        return accepted
    } finally {
        if (!accepted) select(cursor, cursor)
    }
}

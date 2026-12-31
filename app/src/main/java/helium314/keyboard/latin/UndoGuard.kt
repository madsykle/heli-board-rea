// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

/** Main-thread, one-shot permission for a specific cursor position. No editor text is retained. */
internal class UndoGuard {
    private var generation = 0L
    private var expectedCursor = -1
    private var armedAt = 0L
    private var awaitingCursor = false

    fun arm(cursor: Int, now: Long): Long {
        generation++
        expectedCursor = cursor
        awaitingCursor = true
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

    fun acceptsUpdate(token: Long, start: Int, end: Int, composing: Boolean,
                      belated: Boolean, now: Long): Boolean {
        if (token != generation || expectedCursor < 0) return false
        // A previous key can still be in flight until the separator lands.
        if (awaitingCursor && belated && start == end && now - armedAt in 0L until 100L &&
            (start != expectedCursor || composing)) return true
        awaitingCursor = false
        if (composing) cancel()
        return valid(token, start, end, now)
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
    ownsSelection: () -> Boolean,
    selectedMatches: () -> Boolean,
    consume: () -> Boolean,
    commit: () -> Boolean,
    endBatch: () -> Unit,
    verify: () -> Boolean,
    refresh: () -> Unit,
): Boolean {
    var verified = false
    var attempted = false
    try {
        val accepted = try {
            if (start < 0 || start >= cursor) return false
            attempted = true
            select(start, cursor) && ownsSelection() && selectedMatches() && consume() && commit()
        } finally {
            endBatch()
        }
        verified = accepted && verify()
        return verified
    } finally {
        if (attempted) {
            try {
                // Never move a selection the editor or user has since changed.
                if (!verified && ownsSelection()) select(cursor, cursor)
            } finally {
                refresh()
            }
        }
    }
}

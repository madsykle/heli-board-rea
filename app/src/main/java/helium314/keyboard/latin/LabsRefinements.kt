// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.latin.utils.prefs
import kotlin.random.Random

/** Keep the original keys for randomised observations, including pre-upgrade totals. */
internal class RefinementMode(private val base: String, private val toss: () -> Boolean = { Random.nextBoolean() }) {
    private var compare: Boolean? = null
    val prefix get() = if (compare == true) base else base + "daily_"

    fun choose() = compare != true || toss()

    fun select(next: Boolean, finish: () -> Unit): Boolean {
        if (compare == next) return false
        if (compare != null) finish()
        compare = next
        return true
    }

    fun load(context: Context, values: LongArray, finish: () -> Unit) {
        val prefs = context.prefs()
        if (!select(prefs.getBoolean(COMPARE, false), finish)) return
        val key = prefix
        for (i in values.indices) values[i] = prefs.getLong("$key$i", 0L)
    }

    fun save(context: Context, values: LongArray) {
        val key = prefix
        context.prefs().edit {
            values.forEachIndexed { i, value -> putLong("$key$i", value) }
        }
    }

    companion object {
        const val COMPARE = "labs_compare_refinements"
    }
}

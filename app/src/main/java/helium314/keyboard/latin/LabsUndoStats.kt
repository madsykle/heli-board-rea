// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow

/** Main thread only. The controller gates events on the switch and field privacy. */
object LabsUndoStats {
    const val PREF_KEY = "labs_undo_correction"
    // Settings already skips this namespace when reloading keyboard preferences.
    private const val PREFIX = LabsStrip.COUNTER_PREFIX + "undo_"

    internal data class Counts(
        val eligible: Long = 0,
        val offers: Long = 0,
        val shown: Long = 0,
        val taps: Long = 0,
        val blocked: Long = 0,
        val applied: Long = 0,
    )

    internal val results = MutableStateFlow(Counts())
    private enum class Event { ELIGIBLE, OFFER, SHOWN, TAP, BLOCKED, APPLIED }
    private val totals = LongArray(Event.entries.size)
    private var loaded = false
    private var dirty = false

    fun load(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        if (!loaded) {
            val prefs = context.prefs()
            for (event in Event.entries) totals[event.ordinal] = prefs.getLong(PREFIX + event.name, 0L)
            loaded = true
        }
        publish()
    }

    fun save(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs" || !dirty) return
        context.prefs().edit {
            for (event in Event.entries) putLong(PREFIX + event.name, totals[event.ordinal])
        }
        dirty = false
        publish()
    }

    internal fun reset(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        totals.fill(0L)
        loaded = true
        dirty = true
        save(context)
    }

    private fun publish() {
        results.value = Counts(
            totals[Event.ELIGIBLE.ordinal], totals[Event.OFFER.ordinal], totals[Event.SHOWN.ordinal],
            totals[Event.TAP.ordinal], totals[Event.BLOCKED.ordinal], totals[Event.APPLIED.ordinal],
        )
    }

    private fun record(event: Event) {
        if (BuildConfig.BUILD_TYPE != "labs" || !loaded) return
        totals[event.ordinal]++
        dirty = true
    }

    fun eligible() = record(Event.ELIGIBLE)
    fun offer() = record(Event.OFFER)
    fun shown() = record(Event.SHOWN)
    fun tap() = record(Event.TAP)
    fun blocked() = record(Event.BLOCKED)
    fun applied() = record(Event.APPLIED)
}

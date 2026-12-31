// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.ToolbarMode
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.random.Random

internal enum class ToolbarMetric { TAPS, DRAWN, DRAW_US, MISSED, COMPLETED, INTERRUPTED }

internal class ToolbarCounts(val values: LongArray = LongArray(ToolbarMetric.entries.size * 2)) {
    private fun index(reveal: Boolean, metric: ToolbarMetric) =
        (if (reveal) ToolbarMetric.entries.size else 0) + metric.ordinal
    operator fun get(reveal: Boolean, metric: ToolbarMetric) = values[index(reveal, metric)]
    fun add(reveal: Boolean, metric: ToolbarMetric, value: Long = 1L) {
        values[index(reveal, metric)] += value
    }
}

/** One tap owns the incoming row until first draw and, in the animated arm, the end of the reveal. */
internal class ToolbarMotionTrial(private val toss: () -> Boolean = { Random.nextBoolean() }) {
    val counts = ToolbarCounts()
    var active = false
        private set
    var reveal = false
        private set
    var dirty = false
        private set
    private var assigned = false
    private var generation = 0L
    private var pending = false
    private var animating = false
    private var startNs = 0L

    fun field(restarting: Boolean) {
        stop(false)
        if (!assigned || !restarting) reveal = toss()
        assigned = true
        active = true
    }

    fun stop(finished: Boolean) {
        cancel(generation)
        active = false
        if (finished) assigned = false
    }

    private fun add(metric: ToolbarMetric, amount: Long = 1L) {
        counts.add(reveal, metric, amount)
        dirty = true
    }

    fun saved() { dirty = false }

    fun begin(now: Long): Long {
        if (!active) return 0L
        cancel(generation)
        pending = true
        animating = reveal
        startNs = now
        add(ToolbarMetric.TAPS)
        return ++generation
    }

    fun drawn(token: Long, now: Long) {
        if (!pending || generation != token || now < startNs) return
        pending = false
        add(ToolbarMetric.DRAWN)
        add(ToolbarMetric.DRAW_US, (now - startNs) / 1000L)
    }

    fun complete(token: Long) {
        if (!animating || token != generation) return
        animating = false
        add(ToolbarMetric.COMPLETED)
    }

    fun cancel(token: Long) {
        if (token != generation) return
        if (pending) add(ToolbarMetric.MISSED)
        if (animating) add(ToolbarMetric.INTERRUPTED)
        pending = false
        animating = false
    }
}

object LabsToolbarMotion {
    const val PREF_KEY = "labs_toolbar_reveal"
    private const val PREFIX = LabsStrip.COUNTER_PREFIX + "toolbar_"
    private val trial = ToolbarMotionTrial()
    private var loaded = false
    internal val results = MutableStateFlow(ToolbarCounts())
    private var clear: (() -> Unit)? = null

    internal fun load(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val values = trial.counts.values
        if (!loaded) {
            val prefs = context.prefs()
            for (i in values.indices) values[i] = prefs.getLong("$PREFIX$i", 0L)
            loaded = true
        }
        results.value = ToolbarCounts(values.copyOf())
    }

    private fun save(context: Context) {
        val values = trial.counts.values
        context.prefs().edit {
            values.forEachIndexed { i, n -> putLong("$PREFIX$i", n) }
        }
        trial.saved()
        results.value = ToolbarCounts(values.copyOf())
    }

    internal fun reset(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        disable()
        trial.counts.values.fill(0L)
        save(context)
    }

    fun field(context: Context, settings: SettingsValues, editor: EditorInfo, restarting: Boolean) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        clear?.invoke()
        val attrs = settings.mInputAttributes
        if (!settings.mColors.refinedDark || settings.mToolbarMode != ToolbarMode.EXPANDABLE ||
            !touchFieldEligible(settings.mIncognitoModeEnabled, attrs.mIsPasswordField,
                attrs.mNoLearning, editor.inputType, editor.imeOptions) ||
            !context.prefs().getBoolean(PREF_KEY, false)) return disable()
        if (!loaded) load(context)
        trial.field(restarting)
    }

    fun hide(context: Context, finished: Boolean) {
        clear?.invoke()
        trial.stop(finished)
        if (trial.dirty) save(context)
    }

    internal fun disable() {
        clear?.invoke()
        trial.stop(true)
    }

    internal fun enabled(): Boolean {
        if (!trial.active) return false
        val settings = Settings.getValues()
        return settings.mColors.refinedDark && !settings.mIncognitoModeEnabled &&
            settings.mToolbarMode == ToolbarMode.EXPANDABLE
    }

    internal fun begin(onClear: () -> Unit): Long {
        if (!enabled() || Build.VERSION.SDK_INT < 26 || !ValueAnimator.areAnimatorsEnabled()) return 0L
        clear?.invoke()
        clear = onClear
        return trial.begin(System.nanoTime())
    }

    internal val reveal get() = trial.reveal
    internal fun drawn(token: Long) = trial.drawn(token, System.nanoTime())
    internal fun complete(token: Long) = trial.complete(token)
    internal fun cancel(token: Long) {
        trial.cancel(token)
    }

    internal fun detach(onClear: () -> Unit) {
        if (clear === onClear) clear = null
    }
}

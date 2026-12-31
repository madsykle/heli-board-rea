// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.random.Random

internal enum class ReleaseMetric { INSTANT, FADE, INSTANT_DELETE, FADE_DELETE, FINISHED, INTERRUPTED }

internal class ReleaseTrial(private val toss: () -> Boolean = { Random.nextBoolean() }) {
    val totals = LongArray(ReleaseMetric.entries.size)
    var active = false
        private set
    private var assigned = false
    private var fade = false
    private var pending = -1L
    private var next = 0L
    private var running = 0L
    var dirty = false
        private set

    fun field(restarting: Boolean) {
        stop(false)
        if (!assigned || !restarting) fade = toss()
        active = true
        assigned = true
    }

    fun stop(finished: Boolean) {
        finish(running, false)
        pending = -1L
        active = false
        if (finished) assigned = false
    }

    private fun count(metric: ReleaseMetric) {
        totals[metric.ordinal]++
        dirty = true
    }

    fun saved() { dirty = false }

    fun release(now: Long): Long {
        if (!active) return 0L
        finish(running, false)
        count(if (fade) ReleaseMetric.FADE else ReleaseMetric.INSTANT)
        pending = now
        if (fade) running = ++next
        return running
    }

    fun press(delete: Boolean, now: Long) {
        if (active && delete && pending >= 0 && now - pending in 0L..1500L)
            count(if (fade) ReleaseMetric.FADE_DELETE else ReleaseMetric.INSTANT_DELETE)
        pending = -1L
    }

    fun finish(token: Long, completed: Boolean): Boolean {
        if (token == 0L || token != running) return false
        running = 0L
        count(if (completed) ReleaseMetric.FINISHED else ReleaseMetric.INTERRUPTED)
        return true
    }
}

/** Main thread only. The pending cancellation hook exists just for the outgoing balloon. */
object LabsRelease {
    const val PREF_KEY = "labs_preview_release"
    private const val PREFIX = LabsStrip.COUNTER_PREFIX + "release_"
    private val trial = ReleaseTrial()
    private var loaded = false
    private var cancel: Runnable? = null
    internal val results = MutableStateFlow(trial.totals.copyOf())

    internal fun load(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        if (!loaded) {
            val prefs = context.prefs()
            for (i in trial.totals.indices) trial.totals[i] = prefs.getLong("$PREFIX$i", 0L)
            loaded = true
        }
        results.value = trial.totals.copyOf()
    }

    private fun save(context: Context) {
        context.prefs().edit {
            trial.totals.forEachIndexed { i, n -> putLong("$PREFIX$i", n) }
        }
        trial.saved()
        results.value = trial.totals.copyOf()
    }

    internal fun reset(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        disable()
        trial.totals.fill(0L)
        save(context)
    }

    fun field(context: Context, settings: SettingsValues, editor: EditorInfo, restarting: Boolean) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        cancel?.run()
        val attrs = settings.mInputAttributes
        if (!settings.mKeyPreviewPopupOn || !settings.mColors.refinedDark ||
            !touchFieldEligible(settings.mIncognitoModeEnabled, attrs.mIsPasswordField,
                attrs.mNoLearning, editor.inputType, editor.imeOptions) ||
            !context.prefs().getBoolean(PREF_KEY, false)) return disable()
        if (!loaded) load(context)
        trial.field(restarting)
    }

    fun hide(context: Context, finished: Boolean) {
        cancel?.run()
        trial.stop(finished)
        if (trial.dirty) save(context)
    }

    fun disable() {
        cancel?.run()
        trial.stop(true)
    }

    private fun active(): Boolean {
        if (!trial.active) return false
        val settings = Settings.getValues()
        if (settings.mIncognitoModeEnabled || !settings.mColors.refinedDark ||
            !settings.mKeyPreviewPopupOn || Build.VERSION.SDK_INT < 26 || !ValueAnimator.areAnimatorsEnabled()) {
            disable()
            return false
        }
        return true
    }

    fun press(delete: Boolean) {
        if (active()) trial.press(delete, SystemClock.uptimeMillis())
    }

    internal fun start(owner: Runnable): Long {
        if (!active()) return 0L
        cancel?.run()
        val token = trial.release(SystemClock.uptimeMillis())
        if (token != 0L) cancel = owner
        return token
    }

    internal fun finish(token: Long, completed: Boolean) {
        if (trial.finish(token, completed)) cancel = null
    }
}

// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow

/** All entry points run on the main thread. Persist aggregates only at lifecycle boundaries. */
object LabsStrip {
    const val PREF_OVERFLOW = "labs_overflow_slide"
    private const val SLIDES = "labs_overflow_slides"
    private const val ORIGINAL = "labs_overflow_original"
    private const val ALIGNED = "labs_overflow_aligned"
    internal var alignOverflow = false
        private set
    const val PREF_COMPARE = "labs_strip_compare"
    const val COUNTER_PREFIX = "labs_strip_counts_v1_"
    private val trial = StripTrial()
    internal val results = MutableStateFlow(trial.counts.snapshot())
    private var loaded = false
    private var showing = false
    internal var generation = 0
        private set

    internal fun load(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        if (!loaded) {
            val prefs = context.prefs()
            val values = trial.counts.values
            for (i in values.indices) values[i] = prefs.getLong("$COUNTER_PREFIX$i", 0)
            trial.counts.overflow = OverflowCounts(prefs.getLong(SLIDES, 0),
                prefs.getLong(ORIGINAL, 0), prefs.getLong(ALIGNED, 0))
            loaded = true
        }
        results.value = trial.counts.snapshot()
    }

    private fun save(context: Context) {
        if (!trial.dirty) return
        context.prefs().edit {
            val overflow = trial.counts.overflow
            putLong(SLIDES, overflow.slides)
            putLong(ORIGINAL, overflow.original)
            putLong(ALIGNED, overflow.aligned)
            trial.counts.values.forEachIndexed { i, value -> putLong("$COUNTER_PREFIX$i", value) }
        }
        trial.saved()
        results.value = trial.counts.snapshot()
    }

    internal fun reset(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        stop()
        trial.counts.values.fill(0)
        trial.counts.overflow = OverflowCounts()
        context.prefs().edit {
            remove(SLIDES)
            remove(ORIGINAL)
            remove(ALIGNED)
            for (i in trial.counts.values.indices) remove("$COUNTER_PREFIX$i")
        }
        trial.saved()
        results.value = trial.counts.snapshot()
    }

    fun onFieldChanged(context: Context, settings: SettingsValues, editor: EditorInfo) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val attrs = settings.mInputAttributes
        if (!touchFieldEligible(settings.mIncognitoModeEnabled, attrs.mIsPasswordField,
                attrs.mNoLearning, editor.inputType, editor.imeOptions)) return stop()
        val prefs = context.prefs()
        var mask = 0
        for (feature in StripFeature.entries) {
            if (!prefs.getBoolean(feature.key, false)) continue
            if (feature == StripFeature.REVEAL && (!settings.mColors.refinedDark ||
                    Build.VERSION.SDK_INT < 26 || !ValueAnimator.areAnimatorsEnabled())) continue
            mask = mask or feature.bit
        }
        val align = prefs.getBoolean(PREF_OVERFLOW, false)
        if ((mask == 0 && !align) || KeyboardTheme.getCurrentColorThemeName(context) != KeyboardTheme.THEME_IOS27)
            return stop()
        if (!loaded) load(context)
        val compare = prefs.getBoolean(PREF_COMPARE, false)
        if (showing && (trial.enabled != mask || trial.comparing != compare || alignOverflow != align)) generation++
        alignOverflow = align
        trial.start(mask, compare)
        showing = true
    }

    internal fun slide(originalHit: Boolean, alignedHit: Boolean) {
        if (alignOverflow && isActive()) trial.slide(originalHit, alignedHit)
    }

    fun stop() {
        alignOverflow = false
        if (showing || trial.enabled != 0) generation++
        showing = false
        trial.finish()
    }

    fun hide(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        showing = false
        generation++
        trial.interrupt()
        save(context)
    }

    fun isActive(): Boolean {
        if (!showing) return false
        if (!Settings.getValues().mIncognitoModeEnabled) return true
        stop()
        return false
    }

    internal val comparing get() = trial.comparing
    internal fun applied(feature: StripFeature) = trial.treatment and feature.bit != 0

    internal val measuringReveal get() = trial.enabled and StripFeature.REVEAL.bit != 0
    internal fun shouldReveal(eligible: Boolean) = trial.shouldReveal(eligible)
    internal fun drawn(pending: Boolean, revealEligible: Boolean) = trial.drawn(pending, revealEligible)
    internal fun pick(mask: Int, literal: Boolean) = trial.pick(mask, literal, SystemClock.uptimeMillis())
    internal fun hit(prefix: Int, center: Boolean, any: Boolean) {
        if (isActive()) trial.hit(prefix, center, any)
    }

    fun nextKey(delete: Boolean) {
        if (isActive()) trial.nextKey(delete, SystemClock.uptimeMillis())
    }

    fun interrupt() {
        if (showing) trial.interrupt()
    }

    internal fun edit() {
        if (showing) trial.edit()
    }

    internal fun endRun() {
        if (showing) trial.endRun()
    }

    internal fun commit(replaced: Boolean) {
        if (isActive()) trial.commit(replaced)
    }

    internal fun revert() {
        if (isActive()) trial.revert()
    }
}

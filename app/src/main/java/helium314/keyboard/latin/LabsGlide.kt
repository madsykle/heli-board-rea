// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.os.SystemClock
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow

/** UI thread only. Read switches at field start and persist totals at lifecycle boundaries. */
object LabsGlide {
    const val COMPARE = "labs_glide_compare"
    private const val PREFIX = LabsStrip.COUNTER_PREFIX + "glide_"
    private val trial = GlideTrial()
    internal val results = MutableStateFlow(GlideCounts())
    private var loaded = false
    private var showing = false

    fun load(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val totals = trial.counts.values
        if (!loaded) {
            val prefs = context.prefs()
            for (i in totals.indices) totals[i] = prefs.getLong("$PREFIX$i", 0)
            loaded = true
        }
        results.value = GlideCounts(totals.copyOf())
    }

    private fun save(context: Context) {
        val totals = trial.counts.values
        context.prefs().edit {
            totals.forEachIndexed { i, value -> putLong("$PREFIX$i", value) }
        }
        trial.saved()
        results.value = GlideCounts(totals.copyOf())
    }

    internal fun reset(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        stop()
        trial.counts.values.fill(0)
        save(context)
    }

    fun field(context: Context, settings: SettingsValues, editor: EditorInfo, restarting: Boolean) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val attrs = settings.mInputAttributes
        if (!settings.mGestureInputEnabled || !touchFieldEligible(settings.mIncognitoModeEnabled,
                attrs.mIsPasswordField, attrs.mNoLearning, editor.inputType, editor.imeOptions)) return stop()
        val prefs = context.prefs()
        var mask = 0
        if (settings.mGestureTrailEnabled && prefs.getBoolean(GlideFeature.TRAIL.key, false))
            mask = mask or GlideFeature.TRAIL.bit
        if (settings.mSuggestionsEnabled && prefs.getBoolean(GlideFeature.CENTER.key, false))
            mask = mask or GlideFeature.CENTER.bit
        if (mask == 0 || KeyboardTheme.getCurrentColorThemeName(context) != KeyboardTheme.THEME_IOS27)
            return stop()
        if (!loaded) load(context)
        trial.field(mask, prefs.getBoolean(COMPARE, false), restarting)
        showing = true
    }

    fun stop() {
        showing = false
        trial.field(0, false, false)
    }

    fun hide(context: Context, finished: Boolean) {
        showing = false
        if (finished) stop() else trial.interrupt()
        if (trial.dirty) save(context)
    }

    private fun active(): Boolean {
        if (!showing) return false
        if (!Settings.getValues().mIncognitoModeEnabled) return true
        stop()
        return false
    }

    fun start(id: Int) { if (active()) trial.start(id) }
    fun end() { if (active()) trial.end(SystemClock.uptimeMillis()) }
    fun interrupt() { if (showing) trial.interrupt() }
    fun nextKey(delete: Boolean) { if (active()) trial.nextKey(delete, SystemClock.uptimeMillis()) }
    fun update(words: SuggestedWords, fresh: Boolean, tail: Boolean) = active() && trial.update(
        words.mSequenceNumber, fresh && !words.isEmpty && words.getWord(0).isNotEmpty(),
        words.mInputStyle == SuggestedWords.INPUT_STYLE_UPDATE_BATCH, words.mIsObsoleteSuggestions, tail)
    fun center() = active() && trial.applied(GlideFeature.CENTER)
    fun grey() = active() && trial.applied(GlideFeature.TRAIL)
    fun drewTrail() { if (active() && trial.enabled(GlideFeature.TRAIL)) trial.drewTrail() }
    fun drewCenter(id: Int) { if (active()) trial.drewCenter(id) }
}

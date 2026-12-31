// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.content.res.Configuration
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardMode
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.random.Random

internal class UrlStripTrial(private val toss: () -> Boolean = { Random.nextBoolean() }) {
    // Per arm, count eligible fields and sum their last measured main keyboard heights.
    val totals = LongArray(4)
    private var assigned = false
    private var compact = false
    private var height = 0
    private var autofill = false
    var active = false
        private set
    val hidden get() = active && compact && !autofill
    var dirty = false
        private set

    fun start(restarting: Boolean) {
        if (!assigned || !restarting) {
            compact = toss()
            assigned = true
            height = 0
            autofill = false
        }
        active = true
    }

    fun autofill() { autofill = true }

    fun measure(keyboardPx: Int, stripPx: Int) {
        if (!active || keyboardPx <= 0 || stripPx < 0 || (stripPx == 0) != hidden) return
        val base = if (compact) 2 else 0
        if (height == 0) totals[base]++
        totals[base + 1] += (keyboardPx + stripPx - height).toLong()
        height = keyboardPx + stripPx
        dirty = true
    }

    fun stop(finished: Boolean) {
        active = false
        if (finished) assigned = false
    }

    fun saved() { dirty = false }
}

object LabsUrlStrip {
    const val PREF = "labs_compact_url_strip"
    private const val PREFIX = LabsStrip.COUNTER_PREFIX + "url_height_"
    private val trial = UrlStripTrial()
    private var loaded = false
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

    fun field(context: Context, settings: SettingsValues, editor: EditorInfo, restarting: Boolean) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val attrs = settings.mInputAttributes
        if (addressMode(editor.inputType) != KeyboardMode.URL || settings.mSuggestionStripHiddenPerUserSettings ||
            settings.mHasHardwareKeyboard || settings.mIsFloatingKeyboard || !settings.mColors.refinedDark ||
            context.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT ||
            !touchFieldEligible(settings.mIncognitoModeEnabled, attrs.mIsPasswordField, attrs.mNoLearning,
                editor.inputType, editor.imeOptions) || !context.prefs().getBoolean(PREF, false)) return disable()
        if (!loaded) load(context)
        trial.start(restarting)
    }

    fun hidden() = trial.hidden && !Settings.getValues().mIncognitoModeEnabled
    fun autofill(): Boolean {
        if (!trial.active) return false
        val reveal = trial.hidden
        trial.autofill()
        return reveal
    }

    fun measure(keyboardPx: Int, stripPx: Int) {
        if (trial.active && !Settings.getValues().mIncognitoModeEnabled) trial.measure(keyboardPx, stripPx)
    }

    fun disable() = trial.stop(true)

    fun hide(context: Context, finished: Boolean) {
        trial.stop(finished)
        if (!trial.dirty) return
        save(context)
    }

    private fun save(context: Context) {
        context.prefs().edit {
            trial.totals.forEachIndexed { i, value -> putLong("$PREFIX$i", value) }
        }
        results.value = trial.totals.copyOf()
        trial.saved()
    }

    internal fun reset(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        disable()
        trial.totals.fill(0L)
        save(context)
    }
}

// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.view.inputmethod.EditorInfo
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.random.Random

internal enum class TrackpadOption(val pref: String) {
    STEADY("labs_trackpad_steady"), CUE("labs_trackpad_cue"), FADE("labs_trackpad_fade");
    val bit get() = 1 shl ordinal
}

internal class TrackpadTrial(private val toss: () -> Boolean = { Random.nextBoolean() }) {
    // Each arm counts activations, gestures with movement and gestures with a reversal.
    val totals = LongArray(TrackpadOption.entries.size * 6)
    private var enabled = 0
    private var applied = 0
    private var holdMask = 0
    private var held = false
    private var moved = false
    private var reversed = false
    private var previousX = 0
    private var previousY = 0
    var dirty = false
        private set

    fun field(mask: Int, restarting: Boolean) {
        end()
        if (restarting && mask == enabled) return
        enabled = mask
        applied = 0
        for (option in TrackpadOption.entries)
            if (mask and option.bit != 0 && toss()) applied = applied or option.bit
    }

    fun active() = enabled != 0
    fun uses(option: TrackpadOption) = holdMask and applied and option.bit != 0
    fun begin(animations: Boolean = true) {
        if (!active() || held) return
        // A mid-field change to system motion must not bias either fade arm.
        holdMask = if (animations) enabled else enabled and TrackpadOption.FADE.bit.inv()
        held = true
        count(0)
    }

    fun step(x: Int, y: Int) {
        if (!held || (x == 0 && y == 0)) return
        if (!moved) {
            moved = true
            count(1)
        }
        if (!reversed && (previousX * x < 0 || previousY * y < 0)) {
            reversed = true
            count(2)
        }
        previousX = x.compareTo(0)
        previousY = y.compareTo(0)
    }

    fun end() {
        holdMask = 0
        held = false
        moved = false
        reversed = false
        previousX = 0
        previousY = 0
    }

    private fun count(offset: Int) {
        if (holdMask == 0) return
        for (option in TrackpadOption.entries) {
            if (holdMask and option.bit == 0) continue
            val base = option.ordinal * 6 + if (uses(option)) 3 else 0
            totals[base + offset]++
        }
        dirty = true
    }
    fun saved() { dirty = false }
}

object LabsTrackpadFeedback {
    private const val PREFIX = LabsStrip.COUNTER_PREFIX + "trackpad_"
    private val mode = RefinementMode(PREFIX)
    private val trial = TrackpadTrial(mode::choose)
    internal val results = MutableStateFlow(trial.totals.copyOf())
    private var showing = false

    internal fun load(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        mode.load(context, trial.totals) { hide(context, true) }
        results.value = trial.totals.copyOf()
    }

    fun field(context: Context, settings: SettingsValues, editor: EditorInfo, restarting: Boolean) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val attrs = settings.mInputAttributes
        if (!LabsSpaceTrackpad.isEnabled() || !touchFieldEligible(settings.mIncognitoModeEnabled,
                attrs.mIsPasswordField, attrs.mNoLearning, editor.inputType, editor.imeOptions)) return disable()
        val prefs = context.prefs()
        var mask = 0
        if (prefs.getBoolean(TrackpadOption.STEADY.pref, false)) mask = TrackpadOption.STEADY.bit
        if (Build.VERSION.SDK_INT >= 30 && settings.mVibrateOn && prefs.getBoolean(TrackpadOption.CUE.pref, false))
            mask = mask or TrackpadOption.CUE.bit
        if (settings.mColors.refinedDark && Build.VERSION.SDK_INT >= 26 &&
            prefs.getBoolean(TrackpadOption.FADE.pref, false)) mask = mask or TrackpadOption.FADE.bit
        if (mask == 0) return disable()
        load(context)
        trial.field(mask, restarting)
        showing = true
    }

    private fun active(): Boolean {
        if (!showing) return false
        if (LabsSpaceTrackpad.isEnabled() && !Settings.getValues().mIncognitoModeEnabled) return true
        disable()
        return false
    }

    fun begin(): Boolean {
        if (!active()) return false
        trial.begin(Build.VERSION.SDK_INT >= 26 && ValueAnimator.areAnimatorsEnabled())
        return trial.uses(TrackpadOption.CUE)
    }
    fun fade() = active() && trial.uses(TrackpadOption.FADE)
    fun steady() = active() && trial.uses(TrackpadOption.STEADY)
    fun step(x: Int, y: Int) { if (active()) trial.step(x, y) }
    fun end() { if (showing) trial.end() }
    fun disable() {
        showing = false
        trial.field(0, false)
    }

    fun hide(context: Context, finished: Boolean) {
        showing = false
        if (finished) disable() else trial.end()
        if (trial.dirty) save(context)
    }

    private fun save(context: Context) {
        mode.save(context, trial.totals)
        trial.saved()
        results.value = trial.totals.copyOf()
    }

    internal fun reset(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        disable()
        trial.totals.fill(0)
        save(context)
    }
}

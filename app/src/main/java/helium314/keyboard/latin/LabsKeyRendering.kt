// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.os.Build
import android.view.inputmethod.EditorInfo
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow

internal fun highlightTrial(mode: RefinementMode) = PreviewTrial { counts ->
    mode.choosePaired(counts[false, PreviewMetric.GRID_FIELDS], counts[true, PreviewMetric.GRID_FIELDS])
}

/** Independent field assignment and counters. Share the preview trial's timing arithmetic. */
object LabsKeyRendering {
    const val PREF_KEY = "labs_key_highlight"
    private val mode = RefinementMode("labs_key_highlight_counts_")
    private val trial = highlightTrial(mode)
    private var frames: AutoCloseable? = null
    internal val results = MutableStateFlow(PreviewCounts())

    @JvmStatic
    fun supportedDensity(density: Float) =
        density.isFinite() && density >= 1f && density == density.toInt().toFloat()

    internal fun load(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        mode.load(context, trial.counts.values) { hide(context, true) }
        results.value = PreviewCounts(trial.counts.values.copyOf())
    }

    fun field(ime: LatinIME, settings: SettingsValues, editor: EditorInfo, restarting: Boolean) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val attrs = settings.mInputAttributes
        val density = ime.resources.displayMetrics.density
        if (!supportedDensity(density) || !settings.mColors.refinedDark ||
            !touchFieldEligible(settings.mIncognitoModeEnabled,
                attrs.mIsPasswordField, attrs.mNoLearning, editor.inputType, editor.imeOptions) ||
            !ime.prefs().getBoolean(PREF_KEY, false)) return disable()
        load(ime)
        trial.start(restarting)
        frames?.close()
        if (Build.VERSION.SDK_INT >= 24) {
            frames = ime.window.window?.let { PreviewWindowFrames(it, trial) { trial.gridDrawnInWindow && active() } }
        }
    }

    fun active(): Boolean {
        if (!trial.active) return false
        val settings = Settings.getValues()
        if (settings.mIncognitoModeEnabled || !settings.mColors.refinedDark) disable()
        return trial.active
    }

    fun useBand() = trial.active && trial.single
    fun draw(elapsedNs: Long) = trial.gridDraw(elapsedNs)

    private fun stop(finished: Boolean) {
        trial.stop(finished)
        frames?.close()
        frames = null
    }

    fun disable() = stop(true)

    fun hide(context: Context, finished: Boolean) {
        stop(finished)
        if (trial.dirty) save(context)
    }

    private fun save(context: Context) {
        mode.save(context, trial.counts.values)
        trial.saved()
        results.value = PreviewCounts(trial.counts.values.copyOf())
    }

    internal fun reset(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        disable()
        trial.counts.values.fill(0L)
        save(context)
    }
}

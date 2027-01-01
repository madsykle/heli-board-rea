// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.view.inputmethod.EditorInfo
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.random.Random

internal fun fixedPreview(bubble: Boolean, width: Float?, height: Float?) =
    bubble && width != null && height != null && width.isFinite() && height.isFinite() &&
        width > 0f && height > 0f

internal enum class PreviewEntrance {
    RISE, KEEP, INSTANT;

    companion object {
        @JvmStatic
        fun choose(visible: Boolean, animations: Boolean) = when {
            !animations -> INSTANT
            visible -> KEEP
            else -> RISE
        }
    }
}

internal enum class PreviewMetric { REUSED, SETUP_US, NEW, NEW_SETUP_US, DRAWN, DRAW_US, MISSED }

internal class PreviewCounts(val values: LongArray = LongArray(2 * PreviewMetric.entries.size)) {
    private fun index(single: Boolean, metric: PreviewMetric) =
        (if (single) PreviewMetric.entries.size else 0) + metric.ordinal

    operator fun get(single: Boolean, metric: PreviewMetric) = values[index(single, metric)]
    fun add(single: Boolean, metric: PreviewMetric, amount: Long = 1L) {
        values[index(single, metric)] += amount
    }
}

/** A field restart keeps the assignment but invalidates pending frames from the old view. */
internal class PreviewTrial(private val toss: () -> Boolean = { Random.nextBoolean() }) {
    val counts = PreviewCounts()
    private var assigned = false
    var single = false
        private set
    var active = false
        private set
    var generation = 0L
        private set
    var dirty = false
        private set

    fun start(restarting: Boolean) {
        if (!restarting || !assigned) single = toss()
        assigned = true
        active = true
        generation++
    }

    fun stop(finished: Boolean) {
        active = false
        if (finished) assigned = false
        generation++
    }

    fun setup(reused: Boolean, elapsedNs: Long) {
        if (!active || elapsedNs < 0) return
        counts.add(single, if (reused) PreviewMetric.REUSED else PreviewMetric.NEW)
        counts.add(single, if (reused) PreviewMetric.SETUP_US else PreviewMetric.NEW_SETUP_US, elapsedNs / 1000)
        dirty = true
    }

    fun finishFrame(token: Long, drawn: Boolean, elapsedNs: Long) {
        if (!active || token != generation || elapsedNs < 0) return
        counts.add(single, if (drawn) PreviewMetric.DRAWN else PreviewMetric.MISSED)
        if (drawn) counts.add(single, PreviewMetric.DRAW_US, elapsedNs / 1000)
        dirty = true
    }

    fun saved() { dirty = false }
}

/** Main thread. Only aggregate integer counts and durations leave memory, on field boundaries. */
object LabsPreview {
    const val PREF_KEY = "labs_preview_single_measure"
    private const val PREFIX = LabsStrip.COUNTER_PREFIX + "preview_"
    private val mode = RefinementMode(PREFIX)
    private val trial = PreviewTrial(mode::choose)
    internal val results = MutableStateFlow(PreviewCounts())

    internal fun load(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val values = trial.counts.values
        mode.load(context, values) { hide(context, true) }
        results.value = PreviewCounts(values.copyOf())
    }

    private fun save(context: Context) {
        val values = trial.counts.values
        mode.save(context, values)
        trial.saved()
        results.value = PreviewCounts(values.copyOf())
    }

    internal fun reset(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        disable()
        trial.counts.values.fill(0L)
        save(context)
    }

    fun field(context: Context, settings: SettingsValues, editor: EditorInfo, restarting: Boolean) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val attrs = settings.mInputAttributes
        val colors = settings.mColors
        if (!settings.mKeyPreviewPopupOn || !colors.refinedDark ||
            !touchFieldEligible(settings.mIncognitoModeEnabled, attrs.mIsPasswordField,
                attrs.mNoLearning, editor.inputType, editor.imeOptions) ||
            !fixedPreview(colors.previewBubbleAboveKey, colors.keyPreviewWidthRatio, colors.keyPreviewHeightRatio) ||
            !context.prefs().getBoolean(PREF_KEY, false)) return disable()
        load(context)
        trial.start(restarting)
    }

    fun hide(context: Context, finished: Boolean) {
        trial.stop(finished)
        if (trial.dirty) save(context)
    }

    fun disable() = trial.stop(true)

    fun active(): Boolean {
        if (!trial.active) return false
        val settings = Settings.getValues()
        val colors = settings.mColors
        if (settings.mIncognitoModeEnabled || !colors.refinedDark ||
            !fixedPreview(colors.previewBubbleAboveKey, colors.keyPreviewWidthRatio, colors.keyPreviewHeightRatio)) {
            disable()
            return false
        }
        return true
    }

    fun single() = trial.single
    fun generation() = trial.generation
    fun setup(reused: Boolean, elapsedNs: Long) = trial.setup(reused, elapsedNs)
    fun frame(token: Long, drawn: Boolean, elapsedNs: Long) {
        if (active()) trial.finishFrame(token, drawn, elapsedNs)
    }
}

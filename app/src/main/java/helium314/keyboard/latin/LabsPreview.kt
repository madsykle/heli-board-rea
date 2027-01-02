// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.os.Build
import android.view.inputmethod.EditorInfo
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.roundToInt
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

internal enum class PreviewMetric {
    REUSED, SETUP_US, NEW, NEW_SETUP_US, DRAWN, DRAW_US, MISSED,
    INPUT_MS, INPUT_FAST, INPUT_MID, INPUT_SLOW,
    WARM, OVER_ONE, OVER_TWO, REPORTS_LOST, MIN_HZ, MAX_HZ, GRID_DRAWS, GRID_NS, GRID_FIELDS
}

internal class PreviewCounts(val values: LongArray = LongArray(2 * PreviewMetric.entries.size)) {
    // Preserve the seven historic counters for each arm. Append new counters in pairs.
    private fun index(single: Boolean, metric: PreviewMetric): Int {
        val arm = if (single) 1 else 0
        return if (metric.ordinal < 7) arm * 7 + metric.ordinal else 2 * metric.ordinal + arm
    }

    fun rate(single: Boolean, hz: Int) {
        val low = index(single, PreviewMetric.MIN_HZ)
        val high = index(single, PreviewMetric.MAX_HZ)
        if (values[low] == 0L || hz < values[low]) values[low] = hz.toLong()
        if (hz > values[high]) values[high] = hz.toLong()
    }

    operator fun get(single: Boolean, metric: PreviewMetric) = values[index(single, metric)]
    fun add(single: Boolean, metric: PreviewMetric, amount: Long = 1L) {
        values[index(single, metric)] += amount
    }
}

/** A field restart keeps the assignment but invalidates pending frames from the old view. */
internal class PreviewTrial(private val toss: (PreviewCounts) -> Boolean = { Random.nextBoolean() }) {
    val counts = PreviewCounts()
    private var assigned = false
    private var pendingPreviews = 0L
    private var windowGeneration = 0L
    var gridDrawnInWindow = false
        private set
    var gridDrawn = false
        private set
    var single = false
        private set
    var active = false
        private set
    var generation = 0L
        private set
    var dirty = false
        private set

    fun start(restarting: Boolean) {
        finishPendingPreviews()
        if (!restarting || !assigned) {
            single = toss(counts)
            gridDrawn = false
        }
        assigned = true
        active = true
        generation++
        beginWindow()
    }

    fun stop(finished: Boolean) {
        finishPendingPreviews()
        active = false
        if (finished) assigned = false
        generation++
    }

    // The IME can finish the field before the view dismisses its balloons. Charge
    // these misses to the old arm before changing the assignment or invalidating callbacks.
    private fun finishPendingPreviews() {
        if (pendingPreviews == 0L) return
        counts.add(single, PreviewMetric.MISSED, pendingPreviews)
        pendingPreviews = 0L
        dirty = true
    }

    fun setup(reused: Boolean, elapsedNs: Long) {
        if (!active || elapsedNs < 0) return
        pendingPreviews++
        counts.add(single, if (reused) PreviewMetric.REUSED else PreviewMetric.NEW)
        counts.add(single, if (reused) PreviewMetric.SETUP_US else PreviewMetric.NEW_SETUP_US, elapsedNs / 1000)
        dirty = true
    }

    fun finishFrame(token: Long, drawn: Boolean, elapsedNs: Long, inputMs: Long = -1) {
        if (!active || token != generation || elapsedNs < 0 || pendingPreviews == 0L) return
        pendingPreviews--
        counts.add(single, if (drawn) PreviewMetric.DRAWN else PreviewMetric.MISSED)
        if (drawn) counts.add(single, PreviewMetric.DRAW_US, elapsedNs / 1000)
        if (drawn && inputMs >= 0) {
            counts.add(single, PreviewMetric.INPUT_MS, inputMs)
            counts.add(single, when {
                inputMs <= 8 -> PreviewMetric.INPUT_FAST
                inputMs <= 16 -> PreviewMetric.INPUT_MID
                else -> PreviewMetric.INPUT_SLOW
            })
        }
        dirty = true
    }

    fun gridDraw(elapsedNs: Long) {
        if (!active || elapsedNs < 0) return
        gridDrawnInWindow = true
        if (!gridDrawn) {
            counts.add(single, PreviewMetric.GRID_FIELDS)
            gridDrawn = true
        }
        counts.add(single, PreviewMetric.GRID_DRAWS)
        counts.add(single, PreviewMetric.GRID_NS, elapsedNs)
        dirty = true
    }

    // A reattached surface needs a fresh grid draw, but still belongs to the same field.
    fun beginWindow(): Long {
        gridDrawnInWindow = false
        return ++windowGeneration
    }

    fun windowFrame(window: Long, durationNs: Long, warm: Boolean, hz: Float, dropped: Int) {
        if (!active || window != windowGeneration) return
        if (dropped > 0) {
            counts.add(single, PreviewMetric.REPORTS_LOST, dropped.toLong())
            dirty = true
        }
        if (!warm || durationNs < 0 || !hz.isFinite() || hz < 1f) return
        counts.rate(single, hz.roundToInt())
        counts.add(single, PreviewMetric.WARM)
        val periods = durationNs * hz.toDouble() / 1_000_000_000.0
        if (periods > 1.0) counts.add(single, PreviewMetric.OVER_ONE)
        if (periods > 2.0) counts.add(single, PreviewMetric.OVER_TWO)
        dirty = true
    }

    fun saved() { dirty = false }
}

/** Main thread. Only aggregate integer counts and durations leave memory, on field boundaries. */
object LabsPreview {
    const val PREF_KEY = "labs_preview_single_measure"
    private const val PREFIX = LabsStrip.COUNTER_PREFIX + "preview_"
    private val mode = RefinementMode(PREFIX)
    private val trial = PreviewTrial { mode.choose() }
    private var frames: AutoCloseable? = null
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

    fun field(context: LatinIME, settings: SettingsValues, editor: EditorInfo, restarting: Boolean) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val attrs = settings.mInputAttributes
        val colors = settings.mColors
        if (!settings.mKeyPreviewPopupOn || !colors.refinedDark ||
            !touchFieldEligible(settings.mIncognitoModeEnabled, attrs.mIsPasswordField,
                attrs.mNoLearning, editor.inputType, editor.imeOptions) ||
            !fixedPreview(colors.previewBubbleAboveKey, colors.keyPreviewWidthRatio, colors.keyPreviewHeightRatio) ||
            !context.prefs().getBoolean(PREF_KEY, false)) return disable()
        load(context)
        frames?.close()
        frames = null
        trial.start(restarting)
        if (Build.VERSION.SDK_INT >= 24) {
            context.window.window?.let { frames = PreviewWindowFrames(it, trial, ::active) }
        }
    }

    private fun stop(finished: Boolean) {
        trial.stop(finished)
        frames?.close()
        frames = null
    }

    fun hide(context: Context, finished: Boolean) {
        stop(finished)
        if (trial.dirty) save(context)
    }

    fun disable() = stop(true)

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
    fun frame(token: Long, drawn: Boolean, elapsedNs: Long, inputMs: Long) {
        if (active()) trial.finishFrame(token, drawn, elapsedNs, inputMs)
    }
}

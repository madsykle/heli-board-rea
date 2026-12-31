// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.os.SystemClock
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardId
import helium314.keyboard.keyboard.KeyboardMode
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.InputTypeUtils
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

internal fun goProbeAllowed(start: Int, end: Int, composingStart: Int, composingEnd: Int) =
    start == 0 && end == 0 && composingStart < 0 && composingEnd < 0

internal fun emptyGoResult(before: Int?, after: Int?) = before == 0 && after == 0

internal enum class GoMetric { FIELDS, SHOWN, EMPTY_PRESSES, PRESSES }

internal class GoCounts(val values: LongArray = LongArray(GoMetric.entries.size * 2)) {
    private fun index(dim: Boolean, metric: GoMetric) =
        (if (dim) GoMetric.entries.size else 0) + metric.ordinal

    fun add(dim: Boolean, metric: GoMetric) { values[index(dim, metric)]++ }
    operator fun get(dim: Boolean, metric: GoMetric) = values[index(dim, metric)]
}

/** Count a verified empty state once, even when recomposition redraws the key. */
internal class DimGoTrial(private val toss: () -> Boolean = { Random.nextBoolean() }) {
    val counts = GoCounts()
    private var assigned = false
    private var shown = false
    var active = false
        private set
    var dim = false
        private set
    var empty = false
        private set
    var generation = 0L
        private set
    var dirty = false
        private set

    fun field(restarting: Boolean) {
        clear()
        if (!assigned || !restarting) {
            dim = toss()
            assigned = true
            counts.add(dim, GoMetric.FIELDS)
            dirty = true
        }
        active = true
    }

    fun clear() {
        generation++
        empty = false
        shown = false
    }

    fun result(token: Long, verified: Boolean) {
        if (active && token == generation && verified) empty = true
    }

    fun draw(): Boolean {
        if (!active || !empty) return false
        if (!shown) {
            shown = true
            counts.add(dim, GoMetric.SHOWN)
            dirty = true
        }
        return dim
    }

    fun edit(go: Boolean) {
        if (!active) return
        if (go) {
            counts.add(dim, GoMetric.PRESSES)
            if (shown) counts.add(dim, GoMetric.EMPTY_PRESSES)
            dirty = true
        }
        clear()
    }

    fun stop(finished: Boolean) {
        clear()
        active = false
        if (finished) assigned = false
    }

    fun saved() { dirty = false }
}

object LabsDimGo {
    const val ENABLED = "labs_dim_go"
    private const val PREFIX = LabsStrip.COUNTER_PREFIX + "dim_go_"
    private val trial = DimGoTrial()
    internal val results = MutableStateFlow(GoCounts())
    private var loaded = false
    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main) }
    private var pending: Job? = null

    internal fun load(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val values = trial.counts.values
        if (!loaded) {
            val prefs = context.prefs()
            for (i in values.indices) values[i] = prefs.getLong("$PREFIX$i", 0L)
            loaded = true
        }
        results.value = GoCounts(values.copyOf())
    }

    private fun save(context: Context) {
        val values = trial.counts.values
        context.prefs().edit {
            values.forEachIndexed { i, value -> putLong("$PREFIX$i", value) }
        }
        trial.saved()
        results.value = GoCounts(values.copyOf())
    }

    internal fun reset(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        stop(true)
        trial.counts.values.fill(0L)
        save(context)
    }

    private fun eligible(settings: SettingsValues, editor: EditorInfo): Boolean {
        val attrs = settings.mInputAttributes
        return addressMode(editor.inputType) == KeyboardMode.URL &&
            InputTypeUtils.getImeOptionsActionIdFromEditorInfo(editor) == EditorInfo.IME_ACTION_GO &&
            touchFieldEligible(settings.mIncognitoModeEnabled, attrs.mIsPasswordField,
                attrs.mNoLearning, editor.inputType, editor.imeOptions)
    }

    fun field(ime: LatinIME, settings: SettingsValues, editor: EditorInfo, restarting: Boolean) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        if (!eligible(settings, editor) || !ime.prefs().getBoolean(ENABLED, false) ||
            KeyboardTheme.getCurrentColorThemeName(ime) != KeyboardTheme.THEME_IOS27) return stop(true)
        if (!loaded) load(ime)
        trial.field(restarting)
        selection(ime, editor.initialSelStart, editor.initialSelEnd, -1, -1)
    }

    private fun redraw() {
        val view = KeyboardSwitcher.getInstance().mainKeyboardView ?: return
        view.invalidateKey(view.keyboard?.getKey(Constants.CODE_ENTER))
    }

    private fun cancelProbe() {
        pending?.cancel()
        pending = null
        if (trial.empty && trial.dim) redraw()
    }

    fun stop(finished: Boolean) {
        cancelProbe()
        trial.stop(finished)
    }

    fun hide(context: Context, finished: Boolean) {
        stop(finished)
        if (trial.dirty) save(context)
    }

    fun edit(go: Boolean) {
        if (!trial.active) return
        cancelProbe()
        if (Settings.getValues().mIncognitoModeEnabled) return stop(true)
        trial.edit(go)
    }

    fun selection(ime: LatinIME, start: Int, end: Int, composingStart: Int, composingEnd: Int) {
        if (!trial.active) return
        cancelProbe()
        trial.clear()
        if (!goProbeAllowed(start, end, composingStart, composingEnd)) return
        val token = trial.generation
        // A fresh zero selection is only a reason to check. Never block the IME on editor IPC.
        pending = scope.launch {
            delay(90L)
            if (!current(ime, token)) return@launch
            val connection = ime.currentInputConnection ?: return@launch
            val started = SystemClock.uptimeMillis()
            val verified = withContext(Dispatchers.IO) {
                try {
                    val after = connection.getTextAfterCursor(1, 0)?.length
                    isActive && after == 0 && emptyGoResult(connection.getTextBeforeCursor(1, 0)?.length, after)
                } catch (_: RuntimeException) {
                    false
                }
            }
            if (!verified || SystemClock.uptimeMillis() - started > 200L ||
                !current(ime, token) || ime.currentInputConnection !== connection) return@launch
            trial.result(token, true)
            redraw()
        }
    }

    private fun current(ime: LatinIME, token: Long): Boolean {
        if (!trial.active || token != trial.generation || !ime.isInputViewShown) return false
        val editor = ime.currentInputEditorInfo ?: return false
        val connection = ime.mInputLogic.mConnection
        return eligible(Settings.getValues(), editor) && !ime.mInputLogic.isComposingWord &&
            !connection.hasSlowInputConnection() && connection.expectedSelectionStart == 0 &&
            connection.expectedSelectionEnd == 0
    }

    fun dim(id: KeyboardId): Boolean {
        if (!trial.active || !trial.empty || id.mode != KeyboardMode.URL ||
            id.imeAction != EditorInfo.IME_ACTION_GO || id.internalAction != null ||
            Settings.getValues().mIncognitoModeEnabled) return false
        return trial.draw()
    }
}

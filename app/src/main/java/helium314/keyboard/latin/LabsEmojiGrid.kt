// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.content.res.Configuration
import android.os.SystemClock
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.random.Random

internal object EmojiGridGeometry {
    const val COLUMNS = 7
    @JvmStatic fun edge(column: Int, width: Int) = column * width / COLUMNS
    @JvmStatic fun page(saved: Int, count: Int) = saved.coerceIn(0, (count - 1).coerceAtLeast(0))
}

internal fun emojiGridEligible(portrait: Boolean, split: Boolean, spacer: Float, floating: Boolean,
                              oneHanded: Boolean, widthDp: Int) =
    portrait && !split && spacer == 0f && !floating && !oneHanded && widthDp >= 320

internal enum class GridArm { DAILY, ORIGINAL, CHANGED }

internal class GridTotals(val values: LongArray = LongArray(GridArm.entries.size * 8)) {
    private fun base(arm: GridArm) = arm.ordinal * 7
    // Keep the original seven counters per arm in their shipped positions.
    fun searchIndex(arm: GridArm) = GridArm.entries.size * 7 + arm.ordinal
    fun searches(arm: GridArm) = values[searchIndex(arm)]
    fun opened(arm: GridArm) = values[base(arm)]
    fun closedEmpty(arm: GridArm) = values[base(arm) + 1]
    fun picked(arm: GridArm) = (2..6).sumOf { values[base(arm) + it] }
    fun medianBin(arm: GridArm): Int {
        var remaining = (picked(arm) + 1) / 2
        if (remaining == 0L) return -1
        for (i in 0..4) {
            remaining -= values[base(arm) + 2 + i]
            if (remaining <= 0) return i
        }
        return -1
    }

    fun record(arm: GridArm, event: Int) { values[base(arm) + event]++ }
}

/** Only the first selection per open counts. No category or key identity enters the trial. */
internal class GridTrial(private val toss: () -> Boolean = { Random.nextBoolean() }) {
    val totals = GridTotals()
    var arm: GridArm? = null
        private set
    private var openedAt = -1L
    private var revealHandled = false
    var dirty = false
        private set

    fun field(compare: Boolean, restarting: Boolean) {
        close()
        if (restarting && arm != null && (arm != GridArm.DAILY) == compare) return
        arm = if (!compare) GridArm.DAILY else if (toss()) GridArm.CHANGED else GridArm.ORIGINAL
    }

    fun open(now: Long): Boolean {
        val current = arm ?: return false
        if (openedAt == -1L) {
            openedAt = now
            totals.record(current, 0)
            dirty = true
        }
        return current != GridArm.ORIGINAL
    }

    // Setup can repeat while the same panel stays visible, including after its first pick.
    fun reveal(now: Long, animations: Boolean): EmojiEntrance {
        if (arm == null) return EmojiEntrance.INSTANT
        val first = !revealHandled
        revealHandled = true
        if (!animations) return EmojiEntrance.INSTANT
        if (!first) return EmojiEntrance.KEEP
        return if (open(now)) EmojiEntrance.FADE else EmojiEntrance.INSTANT
    }

    fun pick(now: Long) {
        val current = arm ?: return
        if (openedAt < 0 || now < openedAt) return
        val bin = when (now - openedAt) {
            in 0L..499L -> 0
            in 500L..999L -> 1
            in 1000L..1999L -> 2
            in 2000L..3999L -> 3
            else -> 4
        }
        totals.record(current, 2 + bin)
        openedAt = -2L
    }

    fun search() {
        val current = arm ?: return
        if (openedAt < 0) return
        totals.values[totals.searchIndex(current)]++
        openedAt = -2L
    }

    fun close() {
        revealHandled = false
        if (openedAt >= 0) arm?.let { totals.record(it, 1) }
        openedAt = -1L
    }

    fun stop() {
        close()
        arm = null
    }

    fun saved() { dirty = false }
}

object LabsEmojiGrid : EmojiPanelExperiment("labs_emoji_seven", "labs_emoji_compare", "emoji_grid_")

abstract class EmojiPanelExperiment internal constructor(
    val preference: String, val comparePreference: String, namespace: String,
) {
    private val prefix = LabsStrip.COUNTER_PREFIX + namespace
    private val trial = GridTrial()
    internal val results = MutableStateFlow(GridTotals())
    private var loaded = false
    private var showing = false

    internal fun load(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val values = trial.totals.values
        if (!loaded) {
            val prefs = context.prefs()
            for (i in values.indices) values[i] = prefs.getLong("$prefix$i", 0L)
            loaded = true
        }
        results.value = GridTotals(values.copyOf())
    }

    private fun save(context: Context) {
        val values = trial.totals.values
        context.prefs().edit {
            values.forEachIndexed { i, value -> putLong("$prefix$i", value) }
        }
        results.value = GridTotals(values.copyOf())
        trial.saved()
    }

    internal fun reset(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        stop()
        trial.totals.values.fill(0L)
        save(context)
    }

    private fun supported(context: Context, settings: SettingsValues): Boolean {
        val config = context.resources.configuration
        return !settings.mIncognitoModeEnabled && emojiGridEligible(
            config.orientation == Configuration.ORIENTATION_PORTRAIT,
            settings.mIsSplitKeyboardEnabled, settings.mSplitKeyboardSpacerRelativeWidth,
            settings.mIsFloatingKeyboard, settings.mOneHandedModeEnabled, config.screenWidthDp)
    }

    fun field(context: Context, settings: SettingsValues, editor: EditorInfo, restarting: Boolean) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val attrs = settings.mInputAttributes
        if (!supported(context, settings) || !touchFieldEligible(settings.mIncognitoModeEnabled,
                attrs.mIsPasswordField, attrs.mNoLearning, editor.inputType, editor.imeOptions)) return stop()
        val prefs = context.prefs()
        if (!prefs.getBoolean(preference, false) ||
            KeyboardTheme.getCurrentColorThemeName(context) != KeyboardTheme.THEME_IOS27) return stop()
        if (!loaded) load(context)
        trial.field(prefs.getBoolean(comparePreference, false), restarting)
        showing = true
    }

    fun available(context: Context) = showing && supported(context, Settings.getValues())

    fun open(context: Context): Boolean {
        if (!available(context)) return false
        return trial.open(SystemClock.uptimeMillis())
    }

    protected fun reveal(animations: Boolean) = trial.reveal(SystemClock.uptimeMillis(), animations)

    protected fun searchStarted() {
        if (showing && !Settings.getValues().mIncognitoModeEnabled) trial.search()
    }

    fun pick() {
        if (showing && !Settings.getValues().mIncognitoModeEnabled) trial.pick(SystemClock.uptimeMillis())
    }

    fun close() { if (showing) trial.close() }

    fun stop() {
        showing = false
        trial.stop()
    }

    fun hide(context: Context, finished: Boolean) {
        showing = false
        if (finished) trial.stop() else trial.close()
        if (trial.dirty) save(context)
    }
}

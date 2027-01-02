// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.view.inputmethod.EditorInfo
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.prefs
import java.util.concurrent.atomic.AtomicInteger

/** Selected HeliBoard 4.3 changes. Compare the same list or layout within this IME process. */
object LabsUpstream {
    const val GLIDE = "labs_glide_unique"
    const val RECENTS = "labs_more_recents"
    const val CLOSE = "labs_clipboard_target"
    const val SPLIT = "labs_split_layout"
    const val MAX_RECENTS = 80

    @Volatile internal var glide = false
        private set
    internal var recents = false
        private set
    internal var close = false
        private set
    private var split = false

    internal val glideLists = AtomicInteger()
    internal val glideDuplicates = AtomicInteger()
    internal var extraRecents = 0
    internal var closeSize: CloseSize? = null
    internal var restoredSplits = 0
        private set

    /** Return whether a visible layout or suggestion may still need to be replaced. */
    fun endField(): Boolean {
        val active = Port.endField() || glide || recents || close || split
        glide = false
        recents = false
        close = false
        split = false
        return active
    }

    fun field(context: Context, settings: SettingsValues, editor: EditorInfo) {
        endField()
        if (BuildConfig.BUILD_TYPE != "labs" || !eligible(settings, editor)) return
        val prefs = context.prefs()
        Port.field(prefs)
        glide = prefs.getBoolean(GLIDE, false)
        recents = prefs.getBoolean(RECENTS, false)
        close = prefs.getBoolean(CLOSE, false)
        split = prefs.getBoolean(SPLIT, false)
    }

    private fun eligible(settings: SettingsValues, editor: EditorInfo) =
        upstreamEligible(settings.mIncognitoModeEnabled,
            settings.mInputAttributes.mIsPasswordField, settings.mInputAttributes.mNoLearning,
            editor.inputType, editor.imeOptions)

    // A restart can change IME_FLAG_NO_PERSONALIZED_LEARNING without changing the input type.
    fun needsReload(keyboard: Keyboard?, settings: SettingsValues) = keyboard != null &&
        keyboard.mId.isSplitLayout != (split && settings.mIsSplitKeyboardEnabled)

    internal fun splitLayout(settings: SettingsValues, editor: EditorInfo, special: Boolean): Boolean {
        if (!restoreSplit(split, settings.mIsSplitKeyboardEnabled, special) || !eligible(settings, editor))
            return false
        restoredSplits++
        return true
    }
}

internal fun upstreamEligible(incognito: Boolean, password: Boolean, noLearning: Boolean,
                             inputType: Int, imeOptions: Int) = inputType != 0 &&
    touchFieldEligible(incognito, password, noLearning, inputType, imeOptions)

internal fun restoreSplit(enabled: Boolean, requested: Boolean, special: Boolean) =
    enabled && requested && !special

internal data class CloseSize(val original: Int, val width: Int, val height: Int)

internal fun recentLimit(expanded: Boolean, original: Int) =
    if (expanded) LabsUpstream.MAX_RECENTS else original

// Reuse the trailing inset so the text and paste icon keep exactly their old space.
internal fun closeInset(width: Int, maxGlyph: Int) = (width - maxGlyph + 1).coerceAtLeast(0) / 2

/** Keep the winning object and its metadata, even when two differently cased words now match. */
internal inline fun <T> removeGlideDuplicates(items: MutableList<T>, label: (T) -> String): Int {
    val before = items.size
    for (i in items.lastIndex downTo 1) {
        val word = label(items[i])
        if ((0 until i).any { label(items[it]) == word }) items.removeAt(i)
    }
    return before - items.size
}

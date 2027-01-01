// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.emoji

import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.OneShotPreDrawListener
import androidx.core.view.doOnPreDraw
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.keyboard.KeyboardActionListener
import helium314.keyboard.keyboard.MainKeyboardView
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.LabsEmojiNavigation
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.emojiRailOffset
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.supportsEmojiNavigation
import kotlin.math.roundToInt

/** Retain native hit detection, long press, repeat and accessibility for both outside keys. */
private class EndsOnly(source: Keyboard, alpha: Key, delete: Key) : Keyboard(source) {
    private val ends = listOf(alpha, delete)
    override fun getSortedKeys(): List<Key> = ends
    override fun getNearestKeys(x: Int, y: Int): List<Key> = ends
}

/** Reuses the panel's original category views, including descriptions and the recents long press. */
internal class EmojiNavigation(private val panel: EmojiPalettesView, private val top: LinearLayout) {
    private val context = panel.context
    private fun dp(size: Int) = (context.resources.displayMetrics.density * size).roundToInt()
    private val categories = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val rail = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        addView(categories, FrameLayout.LayoutParams(WRAP_CONTENT, MATCH_PARENT))
    }
    private val search = TextView(context).apply {
        setText(R.string.emoji_search_title)
        setTextColor(0xFFD0D0D4.toInt())
        textSize = 15f
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        setSingleLine()
        ellipsize = TextUtils.TruncateAt.END
        setPaddingRelative(dp(12), 0, dp(12), 0)
        val icon = context.getDrawable(R.drawable.sym_keyboard_search_lxx)?.mutate()
        icon?.setTint(0xFFB8B8BD.toInt())
        icon?.setBounds(0, 0, dp(19), dp(19))
        setCompoundDrawablesRelative(icon, null, null, null)
        compoundDrawablePadding = dp(6)
        background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(0x20FFFFFF)
        }
    }

    val tabs: LinearLayout get() = if (rail.parent === panel) categories else top

    private var pendingReveal: OneShotPreDrawListener? = null

    fun cancelReveal() {
        pendingReveal?.removeListener()
        pendingReveal = null
    }

    fun restore() {
        cancelReveal()
        if (rail.parent !== panel) return
        search.setOnClickListener(null)
        top.removeView(search)
        panel.removeView(rail)
        while (categories.childCount > 0) {
            val tab = categories.getChildAt(0)
            categories.removeViewAt(0)
            top.addView(tab, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        }
    }

    fun bind(source: Keyboard, row: MainKeyboardView, listener: KeyboardActionListener): Keyboard {
        val alpha = source.getKey(KeyCode.ALPHA)
        val delete = source.getKey(KeyCode.DELETE)
        val left = alpha?.hitBox?.right ?: 0
        val right = delete?.hitBox?.left ?: 0
        if (alpha == null || delete == null || !Settings.getValues().isSecondaryStripVisible ||
            tabs.childCount == 0 || !supportsEmojiNavigation(source.sortedKeys.size,
                source.getKey(KeyCode.EMOJI_SEARCH) != null, source.getKey(Constants.CODE_SPACE) != null,
                left, right, dp(120)) || !LabsEmojiNavigation.open(context)) {
            restore()
            return source
        }
        if (rail.parent !== panel) {
            while (top.childCount > 0) {
                val tab = top.getChildAt(0)
                top.removeViewAt(0)
                categories.addView(tab, LinearLayout.LayoutParams(dp(44), MATCH_PARENT))
            }
            top.addView(search, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply {
                setMargins(dp(9), dp(5), dp(9), dp(5))
            })
        }
        search.setOnClickListener {
            if (!LabsEmojiNavigation.available(context) || !panel.isShown) return@setOnClickListener
            listener.onPressKey(KeyCode.EMOJI_SEARCH, 0, 1, HapticEvent.KEY_PRESS)
            listener.onCodeInput(KeyCode.EMOJI_SEARCH, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false)
            listener.onReleaseKey(KeyCode.EMOJI_SEARCH, false)
        }
        // Overlay only the empty middle. Offset by the exact native row height, so the extra
        // child consumes zero vertical space and the keyboard view stays attached throughout.
        val rowHeight = source.mOccupiedHeight + row.paddingTop + row.paddingBottom
        val params = LinearLayout.LayoutParams(right - left, alpha.height).apply {
            gravity = Gravity.LEFT
            leftMargin = row.paddingLeft + left
            topMargin = -rowHeight + row.paddingTop + alpha.y
        }
        if (rail.parent === panel) rail.layoutParams = params else panel.addView(rail, params)
        return EndsOnly(source, alpha, delete)
    }

    fun reveal(tab: View?) {
        cancelReveal()
        if (tab == null || tab.parent !== categories) return
        pendingReveal = rail.doOnPreDraw {
            pendingReveal = null
            if (tab.parent !== categories || rail.parent !== panel || !rail.isShown) return@doOnPreDraw
            val offset = emojiRailOffset(tab.left, tab.width, rail.width, categories.width)
            if (offset != null) rail.scrollTo(offset, 0)
        }
    }
}

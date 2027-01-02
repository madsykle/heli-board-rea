/*
 * Copyright (C) 2011 The Android Open Source Project
 * modified
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */
package helium314.keyboard.latin.suggestions

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.SharedPreferences.OnSharedPreferenceChangeListener
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.GestureDetector
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.View.OnLongClickListener
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.LabsDarkStyle
import helium314.keyboard.latin.LabsGlide
import helium314.keyboard.latin.glideSlots
import helium314.keyboard.latin.LabsStrip
import helium314.keyboard.latin.LabsRevealCurve
import helium314.keyboard.latin.LabsToolbarMotion
import helium314.keyboard.latin.LabsUndoStats
import helium314.keyboard.latin.autofillFit
import helium314.keyboard.latin.StripRemoveGesture
import helium314.keyboard.latin.currentStripAction
import helium314.keyboard.latin.remainingStripCandidates
import helium314.keyboard.latin.drawCorrectionPill
import helium314.keyboard.latin.LabsSuggestionOrder
import helium314.keyboard.latin.StripFeature
import helium314.keyboard.latin.showStripRow
import helium314.keyboard.latin.stripSlots
import helium314.keyboard.latin.toolbarOnStripReturn
import helium314.keyboard.latin.R
import helium314.keyboard.latin.SuggestedWords
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.define.DebugFlags
import helium314.keyboard.latin.settings.DebugSettings
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.ToolbarMode
import helium314.keyboard.latin.utils.addPinnedKey
import helium314.keyboard.latin.utils.createToolbarKey
import helium314.keyboard.latin.utils.dpToPx
import helium314.keyboard.latin.utils.getEnabledToolbarKeys
import helium314.keyboard.latin.utils.getPinnedToolbarKeys
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.removeFirst
import helium314.keyboard.latin.utils.removePinnedKey
import helium314.keyboard.latin.utils.setToolbarButtonsActivatedStateOnPrefChange
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.min
import androidx.core.view.isGone
import helium314.keyboard.latin.utils.onClickToolbarKey
import helium314.keyboard.latin.utils.onLongClickToolbarKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Paint between the normal pressed background and the label. No overlay survives a rebind. */
@SuppressLint("AppCompatCustomView")
private class CenterSuggestionView(context: Context) : TextView(context, null, R.attr.suggestionWordStyle) {
    private val refinedDark = Settings.getValues().mColors.refinedDark
    private val inset = (if (refinedDark) 2 else 6).dpToPx(resources)
    private val capsulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (refinedDark) LabsDarkStyle.PILL else LabsDarkStyle.ORIGINAL_PILL
    }
    var showCorrection = false
        set(value) {
            if (field == value) return
            field = value
            // Only the displayed label loses emphasis. The original candidate and tag stay intact.
            if (value && refinedDark && text is android.text.Spanned) text = text.toString()
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        drawCorrectionPill(showCorrection, width, height, inset, refinedDark) { left, top, right, bottom, radius ->
            canvas.drawRoundRect(left + scrollX, top + scrollY, right + scrollX, bottom + scrollY,
                radius, radius, capsulePaint)
        }
        super.onDraw(canvas)
    }
}

@SuppressLint("InflateParams")
class SuggestionStripView(context: Context, attrs: AttributeSet?, defStyle: Int) :
    RelativeLayout(context, attrs, defStyle), View.OnClickListener, OnLongClickListener, OnSharedPreferenceChangeListener {

    /** Construct a [SuggestionStripView] for showing suggestions to be picked by the user. */
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, R.attr.suggestionStripViewStyle)

    interface Listener {
        fun isCurrentStripComposition(words: SuggestedWords): Boolean
        fun pickSuggestionManually(word: SuggestedWordInfo?)
        fun onCodeInput(primaryCode: Int, x: Int, y: Int, isKeyRepeat: Boolean)
        fun removeSuggestion(word: String?)
        fun removeExternalSuggestions()
        fun onSwipeDownOnToolbar()
    }

    private val moreSuggestionsContainer: View
    private val wordViews = ArrayList<TextView>()
    private val debugInfoViews = ArrayList<TextView>()
    private val dividerViews = ArrayList<View>()

    init {
        val inflater = LayoutInflater.from(context)
        inflater.inflate(R.layout.suggestions_strip, this)
        moreSuggestionsContainer = inflater.inflate(R.layout.more_suggestions, null)

        val colors = Settings.getValues().mColors
        colors.setBackground(this, ColorType.STRIP_BACKGROUND)
        repeat(SuggestedWords.MAX_SUGGESTIONS) {
            val word = if (BuildConfig.BUILD_TYPE == "labs" && it == 1)
                CenterSuggestionView(context) else TextView(context, null, R.attr.suggestionWordStyle)
            if (colors.refinedDark) {
                word.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f)
                word.includeFontPadding = false
            }
            word.contentDescription = resources.getString(R.string.spoken_empty_suggestion)
            word.setOnClickListener(this)
            word.setOnLongClickListener(this)
            colors.setBackground(word, ColorType.STRIP_BACKGROUND)
            wordViews.add(word)
            val divider = inflater.inflate(R.layout.suggestion_divider, null)
            // REA fork: a theme may state the colour of the suggestion rules itself. The divider
            // takes its image from the strip style, so it is swapped for a colourless one and tinted
            // here. Themes that state no divider colour keep the style's drawable untouched.
            colors.suggestionsDivider?.let { color ->
                (divider as ImageView).apply {
                    setImageResource(R.drawable.suggestions_strip_divider_tinted)
                    imageTintList = ColorStateList.valueOf(color)
                    // REA fork: a theme may want a shorter rule than the divider drawable brings.
                    // The height is a fraction of the strip, so it follows a changed strip height.
                    colors.suggestionsDividerHeightRatio?.let { ratio ->
                        val height = (resources.getDimensionPixelSize(
                            R.dimen.config_suggestions_strip_height) * ratio).toInt()
                        (drawable?.mutate() as? GradientDrawable)?.let { rule ->
                            // the rule is one flat colour, so scaling the drawable is all it takes;
                            // the view keeps its height and centres the shorter rule in it
                            rule.setSize(rule.intrinsicWidth, height)
                        }
                    }
                }
            }
            dividerViews.add(divider)
            val info = TextView(context, null, R.attr.suggestionWordStyle)
            info.setTextColor(colors.get(ColorType.KEY_TEXT))
            info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, DEBUG_INFO_TEXT_SIZE_IN_DIP)
            debugInfoViews.add(info)
        }

        DEBUG_SUGGESTIONS = context.prefs().getBoolean(DebugSettings.PREF_SHOW_SUGGESTION_INFOS, Defaults.PREF_SHOW_SUGGESTION_INFOS)
    }

    // toolbar views, drawables and setup
    private val toolbar: ViewGroup = findViewById(R.id.toolbar)
    private val toolbarContainer: View = findViewById(R.id.toolbar_container)
    private val pinnedKeys: ViewGroup = findViewById(R.id.pinned_keys)
    private val suggestionsStrip: ViewGroup = findViewById(R.id.suggestions_strip)
    private val toolbarExpandKey = findViewById<ImageButton>(R.id.suggestions_strip_toolbar_key)
    private val incognitoIcon = KeyboardIconsSet.instance.getNewDrawable(ToolbarKey.INCOGNITO.name, context)
    private val trailingTools = Settings.getValues().mColors.refinedDark
    private val toolbarArrowIcon = if (trailingTools) context.getDrawable(R.drawable.ic_refined_tools)
        else KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_TOOLBAR_KEY, context)
    private val closeToolsIcon = if (trailingTools) context.getDrawable(R.drawable.ic_refined_close) else null
    private val defaultToolbarBackground: Drawable = toolbarExpandKey.background
    private val enabledToolKeyBackground = GradientDrawable()
    private var direction = 1 // 1 if LTR, -1 if RTL
    private var toolbarToken = 0L
    private var incomingRow: View? = null
    private var toolbarAnimator: ValueAnimator? = null
    private var suggestionAnimator: ValueAnimator? = null
    private val clearToolbarMotion: () -> Unit = { endToolbarMotion() }
    private var undoChip: TextView? = null
    private var undoDismiss: Runnable? = null

    private val toolbarKeyLayoutParams = LinearLayout.LayoutParams(
        resources.getDimensionPixelSize(R.dimen.config_suggestions_strip_edge_key_width),
        LinearLayout.LayoutParams.MATCH_PARENT
    )

    init {
        val colors = Settings.getValues().mColors

        if (trailingTools) {
            // Move the actual control so accessibility, touch and the visible icon agree.
            // The open toolbar must leave room for it even when its contents scroll.
            (toolbarContainer.layoutParams as LinearLayout.LayoutParams).apply {
                width = 0
                weight = 1f
            }
            findViewById<LinearLayout>(R.id.suggestions_strip_wrapper).bringChildToFront(toolbarExpandKey)
            toolbarExpandKey.scaleType = ImageView.ScaleType.CENTER
            toolbarExpandKey.setPadding(0, 0, 0, 0)
        }
        // expand key
        // weird way of setting size (default is config_suggestions_strip_edge_key_width)
        // but better not change it or people will complain
        val toolbarHeight = min(toolbarExpandKey.layoutParams.height, resources.getDimension(R.dimen.config_suggestions_strip_height).toInt())
        toolbarExpandKey.layoutParams.height = toolbarHeight
        toolbarExpandKey.layoutParams.width = if (trailingTools) 44.dpToPx(resources) else toolbarHeight
        colors.setBackground(toolbarExpandKey, ColorType.STRIP_BACKGROUND) // necessary because background is re-used for defaultToolbarBackground
        colors.setColor(toolbarExpandKey, ColorType.TOOL_BAR_EXPAND_KEY)
        colors.setColor(toolbarExpandKey.background, ColorType.TOOL_BAR_EXPAND_KEY_BACKGROUND)
        // REA fork: a theme may want the toggle as a bare glyph. The disc is dropped *after* the
        // tinting above, so the drawable that the toolbar keys share keeps the state it has always
        // had; only this view's own background goes. Its layout is a fixed square set above and its
        // click listener is untouched, so the touch target and the behaviour do not change.
        colors.toolbarToggleGlyphColor?.let { glyph ->
            toolbarExpandKey.background = null
            colors.setColor(toolbarExpandKey, glyph)
        }

        // background indicator for pinned keys
        val color = colors.get(ColorType.TOOL_BAR_KEY_ENABLED_BACKGROUND) or -0x1000000 // ignore alpha (in Java this is more readable 0xFF000000)
        enabledToolKeyBackground.colors = intArrayOf(color, Color.TRANSPARENT)
        enabledToolKeyBackground.gradientType = GradientDrawable.RADIAL_GRADIENT
        enabledToolKeyBackground.gradientRadius = resources.getDimensionPixelSize(R.dimen.config_suggestions_strip_height) / 2.1f

        val mToolbarMode = if (isGone) ToolbarMode.HIDDEN else Settings.getValues().mToolbarMode
        if (mToolbarMode == ToolbarMode.TOOLBAR_KEYS) {
            setToolbarVisibility(true)
        }

        // toolbar keys setup (no need to hide them any more when locked, because then suggestion strip is gone anyway
        for (key in getEnabledToolbarKeys(context.prefs())) {
            val button = createToolbarKey(context, key)
            button.layoutParams = toolbarKeyLayoutParams
            setupKey(button, colors)
            toolbar.addView(button)
        }
        for (pinnedKey in getPinnedToolbarKeys(context.prefs())) {
            val button = createToolbarKey(context, pinnedKey)
            button.layoutParams = toolbarKeyLayoutParams
            setupKey(button, colors)
            pinnedKeys.addView(button)
            val pinnedKeyInToolbar = toolbar.findViewWithTag<View>(pinnedKey)
            if (pinnedKeyInToolbar != null && Settings.getValues().mQuickPinToolbarKeys)
                pinnedKeyInToolbar.background = enabledToolKeyBackground
        }
        toolbarContainer.doOnNextLayout {
            // set min with of the toolbar so the weight of the toolbar keys actually does something
            // todo: results in requestLayout() improperly called by android.widget.LinearLayout during layout: running second layout pass
            toolbar.minimumWidth = toolbarContainer.width
        }

        updateKeys()
    }

    private lateinit var listener: Listener
    private var suggestedWords = SuggestedWords.getEmptyInstance()
    private var startIndexOfMoreSuggestions = 0
    private var isExternalSuggestionVisible = false // Required to disable the more suggestions if other suggestions are visible
    private val layoutHelper = SuggestionStripLayoutHelper(context, attrs, defStyle, wordViews, dividerViews, debugInfoViews)
    private val moreSuggestionsView = moreSuggestionsContainer.findViewById<MoreSuggestionsView>(R.id.more_suggestions_view).apply {
        val slidingListener = object : SimpleOnGestureListener() {
            override fun onScroll(down: MotionEvent?, me: MotionEvent, deltaX: Float, deltaY: Float): Boolean {
                if (down == null) return false
                val dy = me.y - down.y
                val dx = me.x - down.x

                if (Settings.getValues().mToolbarSwipeDownToHide && dy > 50.dpToPx(resources) && abs(dy) > abs(dx)) {
                    listener.onSwipeDownOnToolbar()
                    return true
                }

                return if (!isExternalSuggestionVisible && toolbarContainer.visibility != VISIBLE && deltaY > 0 && dy < (-10).dpToPx(resources)) showMoreSuggestions()
                else false
            }
        }
        gestureDetector = GestureDetector(context, slidingListener)
    }

    // public stuff

    val isShowingMoreSuggestionPanel get() = moreSuggestionsView.isShowingInParent

    /** A connection back to the input method. */
    fun setListener(newListener: Listener, inputView: View) {
        listener = newListener
        moreSuggestionsView.listener = newListener
        moreSuggestionsView.mainKeyboardView = inputView.findViewById(R.id.keyboard_view)
    }

    fun setRtl(isRtlLanguage: Boolean) {
        val newLayoutDirection: Int
        if (!Settings.getValues().mVarToolbarDirection)
            newLayoutDirection = LAYOUT_DIRECTION_LOCALE
        else {
            newLayoutDirection = if (isRtlLanguage) LAYOUT_DIRECTION_RTL else LAYOUT_DIRECTION_LTR
            direction = if (isRtlLanguage) -1 else 1
            if (!trailingTools)
                toolbarExpandKey.scaleX = (if (toolbarContainer.visibility != VISIBLE) 1f else -1f) * direction
        }
        layoutDirection = newLayoutDirection
        suggestionsStrip.layoutDirection = newLayoutDirection
    }

    fun setToolbarVisibility(toolbarVisible: Boolean) {
        if ((toolbarToken != 0L || (trailingTools && isExternalSuggestionVisible &&
                !Settings.getValues().mIncognitoModeEnabled)) &&
            toolbarVisible != toolbarContainer.isVisible) {
            endToolbarMotion()
            withoutStripTransition { applyToolbarVisibility(toolbarVisible) }
            return
        }
        applyToolbarVisibility(toolbarVisible)
    }

    private fun applyToolbarVisibility(toolbarVisible: Boolean) {
        if (toolbarVisible) {
            endSuggestionReveal()
            dismissCorrectionUndo()
        }
        pinnedKeys.isVisible = !toolbarVisible
        suggestionsStrip.isVisible = !toolbarVisible
        toolbarContainer.isVisible = toolbarVisible

        if (DEBUG_SUGGESTIONS) {
            for (view in debugInfoViews) {
                view.visibility = suggestionsStrip.visibility
            }
        }

        if (trailingTools) {
            toolbarExpandKey.setImageDrawable(if (toolbarVisible) closeToolsIcon else toolbarArrowIcon)
        } else toolbarExpandKey.scaleX = (if (toolbarVisible) -1f else 1f) * direction
    }

    private fun toggleToolbar() {
        val show = !toolbarContainer.isVisible
        if (BuildConfig.BUILD_TYPE != "labs" || !trailingTools || !isShown ||
            isExternalSuggestionVisible || !LabsToolbarMotion.enabled()) {
            setToolbarVisibility(show)
            return
        }
        endSuggestionReveal()
        val initial = if (toolbarAnimator == null) 0.70f
            else (if (show) suggestionsStrip else toolbarContainer).alpha.coerceIn(0.70f, 1f)
        endToolbarMotion()
        val token = LabsToolbarMotion.begin(clearToolbarMotion)
        // Remove outgoing controls from layout and accessibility before revealing the incoming row.
        withoutStripTransition { applyToolbarVisibility(show) }
        if (token == 0L) return
        toolbarToken = token
        val row = if (show) toolbarContainer else suggestionsStrip
        incomingRow = row
        if (!LabsToolbarMotion.reveal) return
        fun paint(progress: Float) {
            row.alpha = progress
            if (!show) pinnedKeys.alpha = progress
            // The closed glyph includes a divider. Leave it upright and keep the hit box fixed.
            toolbarExpandKey.imageAlpha = (255 * progress).toInt()
        }
        paint(initial)
        val animator = ValueAnimator.ofFloat(initial, 1f)
        toolbarAnimator = animator
        animator.duration = 100L
        animator.addUpdateListener { if (toolbarToken == token) paint(it.animatedValue as Float) }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (toolbarToken != token) return
                paint(1f)
                toolbarAnimator = null
                LabsToolbarMotion.complete(token)
                if (incomingRow == null) endToolbarMotion()
            }
        })
        animator.start()
    }

    private fun endToolbarMotion() {
        val token = toolbarToken
        if (token == 0L) return
        toolbarToken = 0L
        incomingRow = null
        toolbarAnimator?.let {
            it.cancel()
            toolbarAnimator = null
            toolbarContainer.alpha = 1f
            suggestionsStrip.alpha = 1f
            pinnedKeys.alpha = 1f
            toolbarExpandKey.imageAlpha = 255
        }
        LabsToolbarMotion.cancel(token)
        LabsToolbarMotion.detach(clearToolbarMotion)
    }

    /** The controller owns field eligibility, the deadline and the final editor check.
     * Keep the chip outside suggestionsStrip so prediction updates can rebuild that row freely. */
    @SuppressLint("AppCompatCustomView")
    fun showCorrectionUndo(onUndo: Runnable, onDismiss: Runnable): Boolean {
        if (BuildConfig.BUILD_TYPE != "labs") return false
        hideCorrectionUndo()
        if (!suggestionsStrip.isShown || windowVisibility != VISIBLE || toolbarContainer.isVisible ||
            isExternalSuggestionVisible || isShowingMoreSuggestionPanel || Settings.getValues().mIncognitoModeEnabled)
            return false

        // Leave at least three readable prediction cells, even with pinned toolbar keys.
        val wrapper = suggestionsStrip.parent as LinearLayout
        val toolsWidth = if (toolbarExpandKey.isVisible) toolbarExpandKey.width + 1.dpToPx(resources) else 0
        val available = wrapper.width - toolsWidth - (if (pinnedKeys.isVisible) pinnedKeys.width else 0)
        val maxWidth = min(96.dpToPx(resources), available - 3 * 64.dpToPx(resources))
        if (maxWidth < 64.dpToPx(resources)) return false
        val chip = object : TextView(context, null, R.attr.suggestionWordStyle) {
            private var counted = false

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                if (!counted && this === undoChip && isShown && width > 0 && height > 0) {
                    counted = true
                    LabsUndoStats.shown()
                }
            }
        }.apply {
            setText(R.string.labs_undo_action)
            contentDescription = context.getString(R.string.labs_undo_action_description)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            includeFontPadding = false
            ellipsize = TextUtils.TruncateAt.END
            val fill = GradientDrawable().apply {
                cornerRadius = 24.dpToPx(resources).toFloat()
                setColor(ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()),
                    intArrayOf(0xFF68686C.toInt(), 0xFF454549.toInt())
                ))
            }
            val side = 3.dpToPx(resources)
            val vertical = 5.dpToPx(resources)
            background = InsetDrawable(fill, side, vertical, side, vertical)
            setPadding(9.dpToPx(resources), 0, 9.dpToPx(resources), 0)
            setOnClickListener { clicked ->
                // A queued click on an old chip must never undo a later correction.
                if (clicked !== undoChip || !clicked.isShown) return@setOnClickListener
                hideCorrectionUndo()
                onUndo.run()
            }
        }
        val width = (chip.paint.measureText(chip.text.toString()).toInt() + 24.dpToPx(resources))
            .coerceIn(64.dpToPx(resources), maxWidth)
        endSuggestionReveal()
        undoChip = chip
        undoDismiss = onDismiss
        withoutStripTransition {
            it.addView(chip, it.indexOfChild(suggestionsStrip) + 1,
                LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.MATCH_PARENT))
        }
        return true
    }

    fun hideCorrectionUndo() {
        val chip = undoChip ?: return
        undoChip = null
        undoDismiss = null
        chip.cancelPendingInputEvents()
        chip.setOnClickListener(null)
        withoutStripTransition { it.removeView(chip) }
    }

    private fun dismissCorrectionUndo() {
        val callback = undoDismiss ?: return
        hideCorrectionUndo()
        callback.run()
    }

    private var trialGeneration = -1
    private var drawnMask = 0
    private var measured = false
    private var remapped = false
    private var glideRow = false
    private var measureGlide = false

    @JvmOverloads
    fun setSuggestions(suggestions: SuggestedWords, isRtlLanguage: Boolean, trialRow: Boolean = false,
                       liveGlide: Boolean = false) {
        clear()
        setRtl(isRtlLanguage)
        suggestedWords = suggestions
        measureGlide = liveGlide && !DEBUG_SUGGESTIONS && layoutHelper.mSuggestionsCountInStrip == 3
        glideRow = measureGlide && LabsGlide.center()
        if (!liveGlide && trialRow && LabsStrip.isActive() && !DEBUG_SUGGESTIONS && layoutHelper.mSuggestionsCountInStrip == 3 &&
            !suggestions.isPunctuationSuggestions && suggestions.size() > 0 &&
            suggestions.getInfo(0) === suggestions.typedWordInfo && suggestions.getWord(0).isNotEmpty()) {
            val eligible = showStripRow(
                typing = suggestions.mInputStyle == SuggestedWords.INPUT_STYLE_TYPING,
                obsolete = suggestions.mIsObsoleteSuggestions,
                hasCandidate = suggestions.size() > 1 && suggestions.getWord(1).isNotEmpty(),
                correcting = suggestions.mWillAutoCorrect,
                quote = LabsStrip.applied(StripFeature.ROLES) &&
                    suggestions.getInfo(0).isKindOf(SuggestedWordInfo.KIND_TYPED),
                comparing = LabsStrip.comparing,
            )
            if (eligible) {
                trialGeneration = LabsStrip.generation
                remapped = LabsStrip.applied(StripFeature.ROLES) || LabsStrip.applied(StripFeature.WIDTHS)
            }
        }
        startIndexOfMoreSuggestions = if (glideRow) {
            val slots = glideSlots(suggestions.size())
            layoutHelper.layoutTrial(context, suggestions, suggestionsStrip, slots.indices,
                slots.overflow, false, true, 0, true)
            slots.overflow
        } else if (remapped) {
            val roles = LabsStrip.applied(StripFeature.ROLES)
            val equal = LabsStrip.applied(StripFeature.WIDTHS)
            val emojiWidth = 44.dpToPx(resources)
            val available = suggestionsStrip.width - 3 * 76.dpToPx(resources) - 2 * layoutHelper.mDividerWidth
            val extras = if (equal) (available / (emojiWidth + layoutHelper.mDividerWidth)).coerceIn(0, 2) else 0
            val slots = stripSlots(suggestions.size(), suggestions.mWillAutoCorrect, roles, extras,
                suggestions::getWord) { suggestions.getInfo(it).isEmoji }
            layoutHelper.layoutTrial(context, suggestions, suggestionsStrip, slots.indices,
                slots.overflow, roles, equal, emojiWidth, false)
            slots.overflow
        } else layoutHelper.layoutAndReturnStartIndexOfMoreSuggestions(
            context, suggestedWords, suggestionsStrip, this
        )
        if (trialGeneration >= 0) {
            (wordViews[1] as? CenterSuggestionView)?.showCorrection =
                LabsStrip.applied(StripFeature.PILL) && pendingCorrection()
        }
        isExternalSuggestionVisible = false
        updateKeys()
    }

    private fun pendingCorrection() = suggestedWords.mWillAutoCorrect &&
        wordViews[1].parent === suggestionsStrip && wordViews[1].tag == SuggestedWords.INDEX_OF_AUTO_CORRECTION

    private fun revealSuggestions() {
        val start = LabsRevealCurve.stripStart((wordViews[1] as? CenterSuggestionView)?.showCorrection == true)
        val animator = ValueAnimator.ofFloat(start, 1f)
        animator.interpolator = LabsRevealCurve
        suggestionAnimator = animator
        suggestionsStrip.alpha = start
        animator.duration = 80L
        animator.addUpdateListener {
            if (suggestionAnimator === it) suggestionsStrip.alpha = it.animatedValue as Float
        }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (suggestionAnimator !== animation) return
                suggestionAnimator = null
                suggestionsStrip.alpha = 1f
            }
        })
        animator.start()
    }

    private fun endSuggestionReveal() {
        val animator = suggestionAnimator ?: return
        suggestionAnimator = null
        animator.cancel()
        suggestionsStrip.alpha = 1f
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (trialGeneration >= 0 && !measured && suggestionsStrip.isShown &&
            suggestionsStrip.width > 0 && trialGeneration == LabsStrip.generation && LabsStrip.isActive()) {
            var visible = 0
            for (position in 0..4) {
                val view = wordViews[position]
                val index = view.tag as? Int ?: continue
                if (view.parent === suggestionsStrip && view.isShown && view.width > 0 && view.text.isNotEmpty())
                    visible = visible or (1 shl index)
            }
            if (visible != 0) {
                val center = wordViews[1]
                val pending = pendingCorrection()
                measured = true
                val revealEligible = LabsStrip.measuringReveal && trailingTools && toolbarToken == 0L &&
                    undoChip == null && !toolbarContainer.isVisible && !isExternalSuggestionVisible &&
                    !suggestedWords.mIsObsoleteSuggestions && suggestedWords.size() > 1 &&
                    suggestedWords.mInputStyle == SuggestedWords.INPUT_STYLE_TYPING &&
                    android.os.Build.VERSION.SDK_INT >= 26 && ValueAnimator.areAnimatorsEnabled()
                if (LabsStrip.shouldReveal(revealEligible)) revealSuggestions()
                drawnMask = LabsStrip.drawn(pending, revealEligible)
                if (LabsStrip.comparing) LabsSuggestionOrder.onStripDrawn(suggestedWords, visible, center.tag as? Int)
            }
        }
        super.dispatchDraw(canvas)
        incomingRow?.let { row ->
            if (row.isShown && row.width > 0 && row.height > 0 && row.alpha > 0f) {
                LabsToolbarMotion.drawn(toolbarToken)
                incomingRow = null
                if (toolbarAnimator == null) endToolbarMotion()
            }
        }
        if (measureGlide && suggestionsStrip.isShown && suggestionsStrip.alpha > 0f && !toolbarContainer.isVisible) {
            val center = wordViews[1]
            if (center.parent === suggestionsStrip && center.tag == 0 && center.isShown &&
                center.width > 0 && center.height > 0 && center.text.isNotEmpty()) {
                LabsGlide.drewCenter(suggestedWords.mSequenceNumber)
                measureGlide = false
            }
        }
    }

    fun discardGlideRow() {
        measureGlide = false
        if (!glideRow) return
        clear()
        suggestedWords = SuggestedWords.getEmptyInstance()
        startIndexOfMoreSuggestions = 0
    }

    // An input session may end without another setSuggestions call.
    fun discardTrialRow() {
        if (trialGeneration >= 0 && (trialGeneration != LabsStrip.generation || !LabsStrip.isActive())) {
            clear()
            suggestedWords = SuggestedWords.getEmptyInstance()
            startIndexOfMoreSuggestions = 0
        }
    }

    fun setExternalSuggestionView(view: View?, addCloseButton: Boolean) {
        endToolbarMotion()
        dismissCorrectionUndo()
        clear()
        isExternalSuggestionVisible = true

        val settings = Settings.getValues()
        val refined = BuildConfig.BUILD_TYPE == "labs" && trailingTools &&
            settings.mColors.refinedDark && !settings.mIncognitoModeEnabled &&
            settings.mInputAttributes.mDarkStyleAllowed
        if (refined && view != null) {
            // Give the content only the space left after the real close key is measured.
            // Wrapping the clipboard card keeps short clips centred and bounds long clips.
            val frame = FrameLayout(context)
            val width = if (addCloseButton) LayoutParams.MATCH_PARENT else LayoutParams.WRAP_CONTENT
            frame.addView(view, FrameLayout.LayoutParams(width, LayoutParams.MATCH_PARENT, Gravity.CENTER))
            suggestionsStrip.addView(frame, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            if (addCloseButton) {
                val close = createToolbarKey(context, ToolbarKey.CLOSE_HISTORY)
                close.layoutParams = LinearLayout.LayoutParams(toolbarKeyLayoutParams.width, LayoutParams.MATCH_PARENT)
                setupKey(close, settings.mColors)
                (close.layoutParams as LinearLayout.LayoutParams).weight = 0f
                close.setOnLongClickListener(null)
                close.isLongClickable = false
                close.setOnClickListener {
                    if (currentStripAction(it.parent === suggestionsStrip && isExternalSuggestionVisible,
                            it.isShown, it.isAttachedToWindow)) listener.removeExternalSuggestions()
                }
                suggestionsStrip.addView(close)
                suggestionsStrip.doOnNextLayout {
                    if (close.isShown && close.parent === suggestionsStrip &&
                        !Settings.getValues().mIncognitoModeEnabled) {
                        LabsDarkStyle.lastAutofillFit = autofillFit(it.width, frame.width,
                            close.width, 30.dpToPx(resources))
                    }
                }
            }
        } else if (addCloseButton) {
            val wrapper = LinearLayout(context)
            suggestionsStrip.doOnNextLayout {
                wrapper.layoutParams = LinearLayout.LayoutParams(suggestionsStrip.width - 30.dpToPx(resources), LayoutParams.MATCH_PARENT)
            }
            wrapper.addView(view)
            suggestionsStrip.addView(wrapper)

            val closeButton = createToolbarKey(context, ToolbarKey.CLOSE_HISTORY)
            closeButton.layoutParams = toolbarKeyLayoutParams
            setupKey(closeButton, Settings.getValues().mColors)
            closeButton.setOnClickListener {
                listener.removeExternalSuggestions()
            }
            suggestionsStrip.addView(closeButton)
        } else {
            suggestionsStrip.addView(view)
        }

        if (Settings.getValues().mAutoHideToolbar) setToolbarVisibility(false)
    }

    fun setMoreSuggestionsHeight(remainingHeight: Int) {
        layoutHelper.setMoreSuggestionsHeight(remainingHeight)
    }

    fun dismissMoreSuggestionsPanel() {
        moreSuggestionsView.dismissPopupKeysPanel()
    }

    // overrides: necessarily public, but not used from outside

    override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) {
        if (BuildConfig.BUILD_TYPE == "labs" && (key == Settings.PREF_ALWAYS_INCOGNITO_MODE ||
                key == LabsToolbarMotion.PREF_KEY || key == LabsDarkStyle.PREF_KEY)) LabsToolbarMotion.disable()
        if (key == Settings.PREF_ALWAYS_INCOGNITO_MODE) {
            discardGlideRow()
            dismissCorrectionUndo()
        }
        setToolbarButtonsActivatedStateOnPrefChange(pinnedKeys, key)
        setToolbarButtonsActivatedStateOnPrefChange(toolbar, key)
        if (trialGeneration >= 0 && (key == Settings.PREF_ALWAYS_INCOGNITO_MODE || key == LabsStrip.PREF_COMPARE ||
                StripFeature.entries.any { it.key == key })) {
            LabsStrip.stop()
            setSuggestions(suggestedWords, direction != 1)
        }
        if (key == Settings.PREF_ALWAYS_INCOGNITO_MODE)
            GlobalScope.launch { delay(10); withContext(Dispatchers.Main) { updateKeys() } }
    }

    override fun onVisibilityChanged(view: View, visibility: Int) {
        super.onVisibilityChanged(view, visibility)
        if (visibility != VISIBLE) {
            endSuggestionReveal()
            endToolbarMotion()
            dismissCorrectionUndo()
        }
        if (view !== this) return
        val mode = if (trailingTools) Settings.getValues().mToolbarMode else null
        val showTools = toolbarOnStripReturn(visibility == VISIBLE, mode)
        if (showTools == null) {
            // Inline suggestions must hide with their parent (upstream issue 386).
            suggestionsStrip.visibility = visibility
            return
        }

        // Clipboard and emoji hide the parent without closing the expanded toolbar.
        // Restore both children and the toggle together, without a disappearing toolbar
        // drawing over the suggestions during the first frame back.
        withoutStripTransition { setToolbarVisibility(showTools) }
    }

    private inline fun withoutStripTransition(action: (LinearLayout) -> Unit) {
        val wrapper = findViewById<LinearLayout>(R.id.suggestions_strip_wrapper)
        val transition = wrapper.layoutTransition
        wrapper.layoutTransition = null
        try {
            action(wrapper)
        } finally {
            wrapper.layoutTransition = transition
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) {
            endSuggestionReveal()
            endToolbarMotion()
            dismissCorrectionUndo()
        }
    }

    override fun onDetachedFromWindow() {
        endSuggestionReveal()
        endToolbarMotion()
        dismissCorrectionUndo()
        super.onDetachedFromWindow()
        dismissMoreSuggestionsPanel()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // Called by the framework when the size is known. Show the important notice if applicable.
        // This may be overridden by showing suggestions later, if applicable.
    }

    override fun dispatchPopulateAccessibilityEvent(event: AccessibilityEvent): Boolean {
        // Don't populate accessibility event with suggested words and voice key.
        return true
    }

    override fun onInterceptTouchEvent(motionEvent: MotionEvent): Boolean {
        // Detecting sliding up finger to show MoreSuggestionsView.
        return moreSuggestionsView.shouldInterceptTouchEvent(motionEvent)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(motionEvent: MotionEvent): Boolean {
        moreSuggestionsView.touchEvent(motionEvent)
        return true
    }

    internal fun acceptsTrialPick(words: SuggestedWords): Boolean =
        words === suggestedWords && trialGeneration >= 0 && trialGeneration == LabsStrip.generation &&
            measured && LabsStrip.isActive() && listener.isCurrentStripComposition(words)

    private fun currentTrialView(view: View) =
        currentStripAction(view.parent === suggestionsStrip, view.isShown, view.isAttachedToWindow) &&
            acceptsTrialPick(suggestedWords)

    override fun onClick(view: View) {
        val tag = view.tag
        if (trialGeneration >= 0 && tag is Int && !currentTrialView(view)) return
        dismissCorrectionUndo()
        if (tag is ToolbarKey) {
            onClickToolbarKey(view) { listener.onCodeInput(it, Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE, false) }
            return
        }
        AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, this, HapticEvent.KEY_PRESS)
        if (view === toolbarExpandKey) {
            toggleToolbar()
        }

        // tag for word views is set in SuggestionStripLayoutHelper (setupWordViewsTextAndColor, layoutPunctuationSuggestions)
        if (tag is Int) {
            if (tag >= suggestedWords.size()) {
                return
            }
            if (trialGeneration >= 0) {
                val literal = if (suggestedWords.mWillAutoCorrect) {
                    tag == 0 || (tag == 2 && suggestedWords.getWord(tag)
                        .equals(suggestedWords.getWord(0), ignoreCase = true))
                } else suggestedWords.getWord(tag) == suggestedWords.getWord(0)
                LabsStrip.pick(drawnMask, literal)
            }
            val wordInfo = suggestedWords.getInfo(tag)
            listener.pickSuggestionManually(wordInfo)
        }
    }

    override fun onLongClick(view: View): Boolean {
        if (view.tag is ToolbarKey) {
            onLongClickToolbarKey(view)
            return true
        }
        AudioAndHapticFeedbackManager.getInstance().performHapticFeedback(this, HapticEvent.KEY_LONG_PRESS)
        return if (view is TextView && wordViews.contains(view)) {
            onLongClickSuggestion(view)
        } else {
            showMoreSuggestions()
        }
    }

    // actually private stuff

    private fun onLongClickToolbarKey(view: View) {
        val tag = view.tag as? ToolbarKey ?: return
        if (!Settings.getValues().mQuickPinToolbarKeys || view.parent === pinnedKeys) {
            onLongClickToolbarKey(view) { code, isRepeat -> listener.onCodeInput(code, Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE, isRepeat) }
        } else if (view.parent === toolbar) {
            AudioAndHapticFeedbackManager.getInstance().performHapticFeedback(this, HapticEvent.KEY_LONG_PRESS)
            val pinnedKeyView = pinnedKeys.findViewWithTag<View>(tag)
            if (pinnedKeyView == null) {
                addKeyToPinnedKeys(tag)
                toolbar.findViewWithTag<View>(tag).background = enabledToolKeyBackground
                addPinnedKey(context.prefs(), tag)
            } else {
                removePinnedKey(context.prefs(), tag)
                toolbar.findViewWithTag<View>(tag).background = defaultToolbarBackground.constantState?.newDrawable(resources)
                pinnedKeys.removeView(pinnedKeyView)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility") // no need for View#performClick, we only return false mostly anyway
    private fun onLongClickSuggestion(wordView: TextView): Boolean {
        if (trialGeneration >= 0 && (wordView.tag !is Int || !currentTrialView(wordView))) return true
        var showIcon = true
        if (wordView.tag is Int) {
            val index = wordView.tag as Int
            val type = suggestedWords.getInfo(index).mSourceDict
            if (type == Dictionary.DICTIONARY_USER_TYPED || type == Dictionary.DICTIONARY_HARDCODED)
                showIcon = false
        }
        val guardRemoval = BuildConfig.BUILD_TYPE == "labs" && trialGeneration >= 0 && showIcon
        if (showIcon) {
            val icon = KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_BIN, context)!!
            Settings.getValues().mColors.setColor(icon, ColorType.REMOVE_SUGGESTION_ICON)
            val w = icon.intrinsicWidth
            val h = icon.intrinsicHeight
            wordView.setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null)
            wordView.ellipsize = TextUtils.TruncateAt.END
            if (guardRemoval) {
                val gesture = StripRemoveGesture()
                val generation = trialGeneration
                wordView.setOnTouchListener { view, event ->
                    val left = view.paddingLeft
                    val top = view.paddingTop + (view.height - view.paddingTop - view.paddingBottom - h) / 2
                    val inside = event.x >= left && event.x < left + w &&
                        event.y >= top && event.y < top + h
                    when (gesture.handle(event.actionMasked, inside)) {
                        StripRemoveGesture.Result.PASS -> false
                        StripRemoveGesture.Result.CONSUME -> true
                        StripRemoveGesture.Result.REMOVE -> {
                            if (generation == trialGeneration && generation >= 0) removeSuggestion(wordView)
                            true
                        }
                    }
                }
            } else {
                val downOk = AtomicBoolean(false)
                wordView.setOnTouchListener { _, motionEvent ->
                    if (motionEvent.action == MotionEvent.ACTION_UP && downOk.get()) {
                        val x = motionEvent.x
                        val y = motionEvent.y
                        if (0 < x && x < w && 0 < y && y < h) {
                            removeSuggestion(wordView)
                            wordView.cancelLongPress()
                            wordView.isPressed = false
                            return@setOnTouchListener true
                        }
                    } else if (motionEvent.action == MotionEvent.ACTION_DOWN) {
                        val x = motionEvent.x
                        val y = motionEvent.y
                        if (0 < x && x < w && 0 < y && y < h) {
                            downOk.set(true)
                        }
                    }
                    false
                }
            }
        }
        if (DebugFlags.DEBUG_ENABLED && (isShowingMoreSuggestionPanel || !showMoreSuggestions())) {
            showSourceDict(wordView)
            return true
        }
        return showMoreSuggestions() || guardRemoval
    }

    private fun showMoreSuggestions(): Boolean {
        if (suggestedWords.size() <= startIndexOfMoreSuggestions) {
            return false
        }
        val trialOwner = if (trialGeneration >= 0) this else null
        if (trialOwner != null && !acceptsTrialPick(suggestedWords)) return false
        if (!moreSuggestionsView.show(
                suggestedWords, startIndexOfMoreSuggestions, moreSuggestionsContainer, layoutHelper, this, trialOwner
        ))
            return false
        dismissCorrectionUndo()
        for (i in 0..<min(startIndexOfMoreSuggestions, wordViews.size)) {
            wordViews[i].isPressed = false
        }
        return true
    }

    private fun showSourceDict(wordView: TextView) {
        val word = wordView.text.toString()
        val index = wordView.tag as? Int ?: return
        if (index >= suggestedWords.size()) return
        val info = suggestedWords.getInfo(index)
        if (!remapped && info.word != word) return

        val text = info.mSourceDict.mDictType + ":" + info.mSourceDict.mLocale
        if (isShowingMoreSuggestionPanel) {
            moreSuggestionsView.dismissPopupKeysPanel()
        }
        KeyboardSwitcher.getInstance().showToast(text, true)
    }

    private fun removeSuggestion(wordView: TextView) {
        val trial = trialGeneration >= 0
        if (trial && !currentTrialView(wordView)) return
        val row = suggestedWords
        val word = if (trial) {
            val index = wordView.tag as? Int ?: return
            row.getWord(index)
        } else wordView.text.toString()
        listener.removeSuggestion(word)
        moreSuggestionsView.dismissPopupKeysPanel()
        if (trial) {
            // This is a display-only copy. Space still uses the engine's original correction.
            val filtered = remainingStripCandidates(row.size(), word, row.mWillAutoCorrect,
                LabsStrip.applied(StripFeature.ROLES), row::getInfo) { it.word }
            if (row.mWillAutoCorrect && !filtered.correcting) LabsStrip.edit()
            val display = SuggestedWords(filtered.candidates, null, row.typedWordInfo, row.mTypedWordValid,
                filtered.correcting, row.mIsObsoleteSuggestions, row.mInputStyle, row.mSequenceNumber)
            setSuggestions(display, direction != 1, trialRow = true)
        } else {
            val suggestedWordInfos = ArrayList<SuggestedWordInfo>()
            for (i in 0..<suggestedWords.size()) {
                val info = suggestedWords.getInfo(i)
                if (info.word != word) suggestedWordInfos.add(info)
            }
            suggestedWords.mRawSuggestions?.removeFirst { it.word == word }
            val newSuggestedWords = SuggestedWords(
                suggestedWordInfos, suggestedWords.mRawSuggestions, suggestedWords.typedWordInfo, suggestedWords.mTypedWordValid,
                suggestedWords.mWillAutoCorrect, suggestedWords.mIsObsoleteSuggestions, suggestedWords.mInputStyle, suggestedWords.mSequenceNumber
            )
            setSuggestions(newSuggestedWords, direction != 1)
        }
        if (!trailingTools || !toolbarContainer.isVisible) suggestionsStrip.isVisible = true

        // Show the toolbar if no suggestions are left and the "Auto show toolbar" setting is enabled
        if (this.suggestedWords.isEmpty && Settings.getValues().mAutoShowToolbar) {
            setToolbarVisibility(true)
        }
    }

    private fun clear() {
        endSuggestionReveal()
        measureGlide = false
        if (trialGeneration >= 0 || glideRow) {
            glideRow = false
            // A delayed View.performClick must never resolve its tag against the next list.
            for (i in 0..4) {
                wordViews[i].cancelPendingInputEvents()
                wordViews[i].cancelLongPress()
                if (wordViews[i].parent === suggestionsStrip) {
                    wordViews[i].isPressed = false
                    wordViews[i].isEnabled = true
                    wordViews[i].ellipsize = null
                    wordViews[i].tag = null
                    wordViews[i].text = null
                    wordViews[i].contentDescription = null
                }
                dividerViews[i].alpha = 1f
            }
            (wordViews[1] as? CenterSuggestionView)?.showCorrection = false
            trialGeneration = -1
            measured = false
            drawnMask = 0
            remapped = false
        }
        suggestionsStrip.removeAllViews()
        if (DEBUG_SUGGESTIONS) removeAllDebugInfoViews()
        if (!toolbarContainer.isVisible)
            suggestionsStrip.isVisible = true
        dismissMoreSuggestionsPanel()
        for (word in wordViews) {
            word.setOnTouchListener(null)
        }
    }

    private fun removeAllDebugInfoViews() {
        for (debugInfoView in debugInfoViews) {
            val parent = debugInfoView.parent
            if (parent is ViewGroup) {
                parent.removeView(debugInfoView)
            }
        }
    }

    fun updateVoiceKey() {
        val show = Settings.getValues().mShowsVoiceInputKey
        toolbar.findViewWithTag<View>(ToolbarKey.VOICE)?.isVisible = show
        pinnedKeys.findViewWithTag<View>(ToolbarKey.VOICE)?.isVisible = show
    }

    private fun updateKeys() {
        updateVoiceKey()
        val settingsValues = Settings.getValues()

        val toolbarIsExpandable = settingsValues.mToolbarMode == ToolbarMode.EXPANDABLE
        if (settingsValues.mIncognitoModeEnabled) {
            toolbarExpandKey.setImageDrawable(incognitoIcon)
            toolbarExpandKey.isVisible = true
        } else {
            toolbarExpandKey.setImageDrawable(
                if (trailingTools && toolbarContainer.isVisible) closeToolsIcon else toolbarArrowIcon)
            toolbarExpandKey.isVisible = toolbarIsExpandable
        }

        toolbarExpandKey.setOnClickListener(if (!toolbarIsExpandable) null else this)
        pinnedKeys.visibility = suggestionsStrip.visibility
        isExternalSuggestionVisible = false
    }

    private fun addKeyToPinnedKeys(pinnedKey: ToolbarKey) {
        val original = toolbar.findViewWithTag<ImageButton>(pinnedKey) ?: return
        // copy the original key to a new ImageButton
        val copy = ImageButton(context, null, R.attr.suggestionWordStyle)
        copy.tag = pinnedKey
        copy.scaleType = original.scaleType
        copy.scaleX = original.scaleX
        copy.scaleY = original.scaleY
        copy.contentDescription = original.contentDescription
        copy.setImageDrawable(original.drawable)
        copy.layoutParams = original.layoutParams
        copy.isActivated = original.isActivated
        setupKey(copy, Settings.getValues().mColors)
        pinnedKeys.addView(copy)
    }

    private fun setupKey(view: ImageButton, colors: Colors) {
        view.setOnClickListener(this)
        view.setOnLongClickListener(this)
        (view.layoutParams as LinearLayout.LayoutParams).weight = 1f
        colors.setColor(view, ColorType.TOOL_BAR_KEY)
        colors.setBackground(view, ColorType.STRIP_BACKGROUND)
    }

    companion object {
        @JvmField
        var DEBUG_SUGGESTIONS = false
        private const val DEBUG_INFO_TEXT_SIZE_IN_DIP = 6.5f
        private val TAG = SuggestionStripView::class.java.simpleName
    }
}

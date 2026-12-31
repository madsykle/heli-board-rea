// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.SharedPreferences
import android.os.SystemClock
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.suggestions.SuggestionStripView
import helium314.keyboard.latin.utils.prefs

/** One owner per IME. Keep only metadata between callbacks. InputLogic already owns the composition. */
class LabsCorrectionUndo(private val ime: LatinIME) : SharedPreferences.OnSharedPreferenceChangeListener {
    private val guard = UndoGuard()
    private var enabled = false
    private var listening = false
    private var token = 0L
    private var compositionId = 0
    private var strip: SuggestionStripView? = null
    private val logic get() = ime.mInputLogic
    private val connection get() = logic.mConnection
    private val expire = Runnable { cancel() }

    fun start() {
        finish()
        if (BuildConfig.BUILD_TYPE != "labs" || !eligibleField()) return
        val prefs = ime.prefs()
        prefs.registerOnSharedPreferenceChangeListener(this)
        listening = true
        enabled = prefs.getBoolean(LabsUndoStats.PREF_KEY, false)
        if (enabled) LabsUndoStats.load(ime)
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) {
        if (!listening || (key != null && key != LabsUndoStats.PREF_KEY &&
                key != Settings.PREF_ALWAYS_INCOGNITO_MODE)) return
        cancel()
        enabled = eligibleField() && prefs.getBoolean(LabsUndoStats.PREF_KEY, false)
        if (enabled) LabsUndoStats.load(ime)
    }

    fun finish() {
        cancel()
        if (!listening) return
        listening = false
        enabled = false
        ime.prefs().unregisterOnSharedPreferenceChangeListener(this)
        LabsUndoStats.save(ime)
    }

    private fun eligibleField(): Boolean {
        val editor = ime.currentInputEditorInfo ?: return false
        val settings = Settings.getValues()
        val attrs = settings.mInputAttributes
        return editor.inputType != 0 && !ime.isEmojiSearch &&
            touchFieldEligible(settings.mIncognitoModeEnabled, attrs.mIsPasswordField,
                attrs.mNoLearning, editor.inputType, editor.imeOptions)
    }

    fun cancel() {
        if (token == 0L) return
        guard.cancel()
        token = 0
        ime.mHandler.removeCallbacks(expire)
        strip?.hideCorrectionUndo()
        strip = null
    }

    fun beforeKey(): Boolean {
        cancel()
        return enabled && logic.isComposingTapInput
    }

    fun selection(oldStart: Int, oldEnd: Int, start: Int, end: Int, composingStart: Int, composingEnd: Int) {
        if (token == 0L) return
        val belated = connection.isBelatedExpectedUpdate(oldStart, start, oldEnd, end, composingStart, composingEnd)
        if (!guard.acceptsUpdate(token, start, end, composingStart >= 0 || composingEnd >= 0,
                belated, SystemClock.uptimeMillis())) cancel()
    }

    fun afterCorrection(view: SuggestionStripView) {
        if (!enabled || !eligibleField() || !ime.isInputViewShown || !view.isShown ||
            logic.isComposingWord || connection.hasSlowInputConnection() || connection.hasSelection()) return
        val last = logic.mLastComposedWord
        val cursor = connection.expectedSelectionStart
        if (!last.canRevertCommit() || last.mTypedWord.isEmpty() || last.mSeparatorString.isEmpty() ||
            cursor < last.mCommittedWord.length + last.mSeparatorString.length) return
        LabsUndoStats.eligible()
        val id = guard.arm(cursor, SystemClock.uptimeMillis())
        token = id
        compositionId = System.identityHashCode(last)
        strip = view
        ime.mHandler.postDelayed(expire, 5_000L)
        // Let the separator batch finish. Fast subsequent typing cancels before any editor IPC.
        ime.mHandler.postDelayed({ offer(id) }, 100L)
    }

    private fun current(id: Long): Boolean =
        id == token && enabled && ime.isInputViewShown && strip?.isShown == true &&
            !logic.isComposingWord && !connection.hasSlowInputConnection() &&
            guard.valid(id, connection.expectedSelectionStart, connection.expectedSelectionEnd,
                SystemClock.uptimeMillis()) && eligibleField() &&
            System.identityHashCode(logic.mLastComposedWord) == compositionId &&
            logic.mLastComposedWord.canRevertCommit()

    private fun freshMatch(id: Long, ic: InputConnection): Boolean {
        if (!current(id)) return false
        val last = logic.mLastComposedWord
        val size = last.mCommittedWord.length + last.mSeparatorString.length
        if (size !in 2..256) return false
        val start = SystemClock.uptimeMillis()
        val actual = ic.getTextBeforeCursor(size, 0)
        return SystemClock.uptimeMillis() - start <= 100 && current(id) &&
            matchesUndoSuffix(actual, last.mCommittedWord, last.mSeparatorString)
    }

    private fun offer(id: Long) {
        if (token != id) return
        val ic = ime.currentInputConnection
        val matches = try { ic != null && freshMatch(id, ic) } catch (_: RuntimeException) { false }
        if (!matches) return cancel()
        LabsUndoStats.offer()
        val shown = strip?.showCorrectionUndo(Runnable {
            if (id == token) {
                LabsUndoStats.tap()
                ime.mHandler.post { apply(id) }
            }
        }, Runnable { if (id == token) cancel() })
        if (shown != true) cancel()
    }

    private fun apply(id: Long) {
        if (token != id) {
            LabsUndoStats.blocked()
            return
        }
        val ic = ime.currentInputConnection
        val applied = try {
            ic != null && current(id) && replace(ic, id)
        } catch (_: RuntimeException) {
            // A disconnect or unsupported operation must never result in an unguarded retry.
            false
        } finally {
            cancel()
        }
        if (applied) LabsUndoStats.applied() else LabsUndoStats.blocked()
    }

    private fun replace(ic: InputConnection, id: Long): Boolean {
        val cursor = connection.expectedSelectionStart
        val last = logic.mLastComposedWord
        val size = last.mCommittedWord.length + last.mSeparatorString.length
        val request = ExtractedTextRequest().apply { hintMaxChars = size + 1; hintMaxLines = 1 }
        val started = SystemClock.uptimeMillis()
        fun at(start: Int, end: Int): Boolean {
            val snapshot = ic.getExtractedText(request, 0) ?: return false
            return snapshot.startOffset + snapshot.selectionStart == start &&
                snapshot.startOffset + snapshot.selectionEnd == end
        }
        if (!at(cursor, cursor) || !freshMatch(id, ic) || SystemClock.uptimeMillis() - started > 150)
            return false
        // Android 11 has no compare-and-replace. Check the actual selected range and its
        // contents within one batch, then replace it in a single commit, never with Delete.
        val newSize = last.mTypedWord.length + last.mSeparatorString.length
        val newCursor = cursor - size + newSize
        if (!ic.beginBatchEdit()) return false
        val verified = replaceUndoSelection(cursor - size, cursor, ic::setSelection,
            ownsSelection = { ime.currentInputConnection === ic && at(cursor - size, cursor) },
            selectedMatches = {
                matchesUndoSuffix(ic.getSelectedText(0), last.mCommittedWord, last.mSeparatorString)
            },
            consume = {
                current(id) && ime.currentInputConnection === ic && logic.mLastComposedWord === last &&
                    SystemClock.uptimeMillis() - started <= 250 &&
                    guard.consume(id, cursor, cursor, SystemClock.uptimeMillis())
            },
            commit = { ic.commitText(last.mTypedWord + last.mSeparatorString, 1) },
            endBatch = { ic.endBatchEdit() },
            verify = {
                ime.currentInputConnection === ic && at(newCursor, newCursor) &&
                    matchesUndoSuffix(ic.getTextBeforeCursor(newSize, 0), last.mTypedWord, last.mSeparatorString)
            },
            refresh = {
                // Even a failed batch can change text without moving the cursor.
                last.deactivate()
                if (ime.currentInputConnection === ic) {
                    val range = try { ic.getExtractedText(request, 0) } catch (_: RuntimeException) { null }
                    val start = range?.let { it.startOffset + it.selectionStart } ?: -1
                    val end = range?.let { it.startOffset + it.selectionEnd } ?: -1
                    connection.resetCachesUponCursorMoveAndReturnSuccess(start, end, false)
                    ime.mHandler.postUpdateShiftState()
                    ime.mHandler.postUpdateSuggestionStrip(SuggestedWords.INPUT_STYLE_NONE)
                }
            })
        if (verified) logic.finishCorrectionUndo(Settings.getValues())
        return verified
    }
}

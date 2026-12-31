// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardId
import helium314.keyboard.keyboard.KeyboardMode
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.InputTypeUtils
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.random.Random

enum class AddressArm { DAILY, OFF, ON }

internal fun addressMode(inputType: Int): KeyboardMode? {
    if (!InputTypeUtils.isUriOrEmailType(inputType)) return null
    return if ((inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_URI)
        KeyboardMode.URL else KeyboardMode.EMAIL
}

internal class AddressCounts(val values: LongArray = LongArray(4 * AddressArm.entries.size)) {
    fun base(mode: KeyboardMode, arm: AddressArm) =
        (arm.ordinal * 2 + if (mode == KeyboardMode.URL) 0 else 1) * 2
}

/** Count one field on its first supported alphabet layout, then actual changes into symbols. */
internal class AddressTrial(private val toss: () -> Boolean = { Random.nextBoolean() }) {
    val counts = AddressCounts()
    var arm: AddressArm? = null
        private set
    var mode: KeyboardMode? = null
        private set
    var active = false
        private set
    var dirty = false
        private set
    private var counted = false
    private var fromAlphabet = false

    fun field(next: KeyboardMode, compare: Boolean, restarting: Boolean) {
        if (!restarting || mode != next || compare != (arm != AddressArm.DAILY)) {
            mode = next
            arm = if (!compare) AddressArm.DAILY else if (toss()) AddressArm.ON else AddressArm.OFF
            counted = false
        }
        fromAlphabet = false
        active = true
    }

    fun hide(finished: Boolean) {
        active = false
        fromAlphabet = false
        if (finished) {
            mode = null
            arm = null
            counted = false
        }
    }

    fun keyboard(element: KeyboardElement, supported: Boolean) {
        if (!active) return
        val index = counts.base(mode ?: return, arm ?: return)
        if (element.isAlphabet && supported && !counted) {
            counts.values[index]++
            counted = true
            dirty = true
        }
        if (fromAlphabet && (element == KeyboardElement.SYMBOLS || element == KeyboardElement.SYMBOLS_SHIFTED)) {
            counts.values[index + 1]++
            dirty = true
        }
        fromAlphabet = element.isAlphabet && supported
    }

    fun saved() { dirty = false }
}

object LabsAddress {
    const val ENABLED = "labs_address_period"
    const val COMPARE = "labs_address_compare"
    private const val PREFIX = LabsStrip.COUNTER_PREFIX + "address_"
    private val trial = AddressTrial()
    internal val results = MutableStateFlow(AddressCounts())
    private var loaded = false

    internal fun load(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val values = trial.counts.values
        if (!loaded) {
            val prefs = context.prefs()
            for (i in values.indices) values[i] = prefs.getLong("$PREFIX$i", 0L)
            loaded = true
        }
        results.value = AddressCounts(values.copyOf())
    }

    fun field(context: Context, settings: SettingsValues, editor: EditorInfo, restarting: Boolean) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        val mode = addressMode(editor.inputType) ?: return disable()
        val attrs = settings.mInputAttributes
        if (settings.mIsSplitKeyboardEnabled || !touchFieldEligible(settings.mIncognitoModeEnabled,
                attrs.mIsPasswordField, attrs.mNoLearning, editor.inputType, editor.imeOptions)) return disable()
        val prefs = context.prefs()
        if (!prefs.getBoolean(ENABLED, false)) return disable()
        if (!loaded) load(context)
        trial.field(mode, prefs.getBoolean(COMPARE, false), restarting)
    }

    internal fun armFor(editor: EditorInfo, settings: SettingsValues): AddressArm? {
        if (!trial.active || trial.mode != addressMode(editor.inputType) || settings.mIsSplitKeyboardEnabled)
            return null
        val attrs = settings.mInputAttributes
        return if (touchFieldEligible(settings.mIncognitoModeEnabled, attrs.mIsPasswordField,
                attrs.mNoLearning, editor.inputType, editor.imeOptions)) trial.arm else null
    }

    fun needsReload(keyboard: Keyboard?) =
        keyboard?.mId?.addressArm != (if (trial.active) trial.arm else null)

    fun keyboard(id: KeyboardId) {
        if (!trial.active || id.addressArm != trial.arm || id.mode != trial.mode) return
        if (Settings.getValues().mIncognitoModeEnabled) return disable()
        trial.keyboard(id.element, id.addressRowSupported)
    }

    fun disable() = trial.hide(true)

    fun hide(context: Context, finished: Boolean) {
        trial.hide(finished)
        if (trial.dirty) save(context)
    }

    private fun save(context: Context) {
        val values = trial.counts.values
        context.prefs().edit {
            values.forEachIndexed { i, value -> putLong("$PREFIX$i", value) }
        }
        trial.saved()
        results.value = AddressCounts(values.copyOf())
    }

    internal fun reset(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        disable()
        trial.counts.values.fill(0L)
        save(context)
    }
}

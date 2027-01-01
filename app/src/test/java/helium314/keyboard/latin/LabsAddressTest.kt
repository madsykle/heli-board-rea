// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.text.InputType
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardMode
import helium314.keyboard.keyboard.internal.keyboard_parser.addressPeriodIndex
import helium314.keyboard.keyboard.internal.keyboard_parser.addressPeriodSelector
import helium314.keyboard.keyboard.internal.keyboard_parser.widenReturn
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyData
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyLabel
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyType
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.TextKeyData
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.VariationSelector
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LabsAddressTest {
    @Test
    fun widerReturnPreservesActionsAndRoomForAnAddressPeriod() {
        val original = listOf<KeyData>(TextKeyData(label = KeyLabel.SYMBOL_ALPHA, width = 0.15f),
            TextKeyData(label = "emoji"), TextKeyData(label = KeyLabel.SPACE, width = -1f),
            TextKeyData(label = KeyLabel.ACTION, width = 0.15f, labelFlags = 16))
        val row = original.toMutableList()
        assertEquals(0.15f, widenReturn(row, 0.1f))
        assertEquals(listOf(0.125f, 0.125f, -1f, 0.25f), row.map { it.width })
        assertEquals(original.map { it.label }, row.map { it.label })
        assertEquals(16, row.last().labelFlags)
        assertEquals(0.15f, original.last().width)
        assertEquals(3, addressPeriodIndex(row, 0.1f))
        assertEquals(0.25f, widenReturn(row, 0.1f))
        for ((index, replacement) in listOf(1 to TextKeyData(label = KeyLabel.COMMA),
            2 to original[2].copy(newWidth = 0.5f), 3 to original[3].copy(newWidth = 0.3f))) {
            val other = original.toMutableList()
            other[index] = replacement
            val untouched = other.toList()
            assertNull(widenReturn(other, 0.1f))
            assertEquals(untouched, other)
        }
    }

    @Test
    fun selectorAndEditorTypeOnlyMatchAddresses() {
        fun mode(variation: Int) = addressMode(InputType.TYPE_CLASS_TEXT or variation)
        assertEquals(KeyboardMode.URL, mode(InputType.TYPE_TEXT_VARIATION_URI))
        assertEquals(KeyboardMode.EMAIL, mode(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertEquals(KeyboardMode.EMAIL, mode(InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS))
        assertNull(mode(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertNull(mode(InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT))
        assertNull(addressMode(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_TEXT_VARIATION_URI))
        val selector = addressPeriodSelector as VariationSelector
        assertNull(selector.password)
        assertNull(selector.normal)
        assertNull(selector.default)
        for (key in listOf(selector.uri, selector.email)) {
            assertEquals(".", (key as KeyData).label)
            assertEquals(0.1f, key.width)
        }
    }

    @Test
    fun onlyShrinkOneFlexibleSpaceWhenItHasRoom() {
        val space = TextKeyData(label = KeyLabel.SPACE)
        val action = TextKeyData(label = KeyLabel.ACTION, width = 0.25f)
        val left = TextKeyData(label = KeyLabel.SYMBOL_ALPHA, width = 0.125f)
        val other = TextKeyData(label = "emoji", width = 0.125f)
        fun index(vararg keys: KeyData) = addressPeriodIndex(listOf(left, other, *keys, action), 0.1f)
        assertEquals(3, index(space))
        assertEquals(3, index(space.copy(newWidth = -1f)))
        assertEquals(-1, index(space.copy(newWidth = 0.5f)))
        assertEquals(-1, index(space, space))
        assertEquals(-1, index(space, TextKeyData(label = ".")))
        assertEquals(-1, index(space, TextKeyData(label = KeyLabel.PERIOD)))
        assertEquals(-1, index(space, TextKeyData(label = KeyLabel.ZWNJ)))
        assertEquals(-1, index(space, TextKeyData(type = KeyType.PLACEHOLDER)))
        assertEquals(-1, index(space, TextKeyData(label = "/", width = 0.2f)))
    }

    @Test
    fun countSupportedFieldsAndActualLayerChangesOnly() {
        var calls = 0
        val trial = AddressTrial { ++calls == 1 }
        val mode = KeyboardMode.URL
        trial.field(mode, true, false)
        trial.keyboard(KeyboardElement.ALPHABET, false)
        trial.keyboard(KeyboardElement.SYMBOLS, false)
        trial.keyboard(KeyboardElement.ALPHABET, true)
        trial.keyboard(KeyboardElement.ALPHABET_MANUAL_SHIFTED, true)
        trial.keyboard(KeyboardElement.SYMBOLS, false)
        trial.keyboard(KeyboardElement.SYMBOLS_SHIFTED, false)
        trial.hide(false)
        trial.field(mode, true, true)
        trial.keyboard(KeyboardElement.ALPHABET, true)
        trial.keyboard(KeyboardElement.SYMBOLS, false)
        assertEquals(1, calls)
        val index = trial.counts.base(mode, AddressArm.ON)
        assertEquals(1L, trial.counts.values[index])
        assertEquals(2L, trial.counts.values[index + 1])
        trial.hide(true)
        trial.field(mode, true, false)
        assertEquals(AddressArm.OFF, trial.arm)
        trial.field(KeyboardMode.EMAIL, false, false)
        assertEquals(AddressArm.DAILY, trial.arm)
        trial.keyboard(KeyboardElement.ALPHABET, true)
        trial.hide(true)
        trial.keyboard(KeyboardElement.SYMBOLS, false)
        assertEquals(4L, trial.counts.values.sum())
    }
}

// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

/** Shared by the iOS 27 Dark renderer and the two fixed samples in Labs. */
object LabsDarkStyle {
    const val PREF_KEY = "labs_refined_dark"
    const val PANEL = 0xEB19191B.toInt()
    const val KEY = 0xB84C4C4E.toInt()
    const val POPUP = 0xFF626265.toInt()
    const val TEXT = 0xFFFAFAFC.toInt()
    const val SUGGESTION = 0xFFDEDEE1.toInt()
    const val SECONDARY = 0xFFD1D1D5.toInt()
    const val PILL = 0xFF707073.toInt()
    const val ORIGINAL_PILL = 0x2EFFFFFF

    @JvmStatic
    fun allowsField(inputType: Int, imeOptions: Int) = inputType != 0 &&
        touchFieldEligible(false, false, false, inputType, imeOptions)
}

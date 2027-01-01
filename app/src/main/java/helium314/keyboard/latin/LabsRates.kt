// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

/** Difference of independently normalised rates. An empty arm has no observed rate. */
internal fun rateChange(
    control: Long, controlTotal: Long, changed: Long, changedTotal: Long, scale: Double,
): Double? {
    if (controlTotal <= 0 || changedTotal <= 0) return null
    return (changed.toDouble() / changedTotal - control.toDouble() / controlTotal) * scale
}

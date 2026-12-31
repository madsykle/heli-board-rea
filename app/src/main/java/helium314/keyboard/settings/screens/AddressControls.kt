// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import helium314.keyboard.keyboard.KeyboardMode
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.AddressArm
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.LabsAddress
import helium314.keyboard.latin.R
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.SwitchPreference

@Composable
internal fun AddressControls() {
    if (BuildConfig.BUILD_TYPE != "labs") return
    val ctx = LocalContext.current
    val counts by LabsAddress.results.collectAsState()
    LaunchedEffect(ctx) { LabsAddress.load(ctx) }
    val changed: (Boolean) -> Unit = {
        LabsAddress.disable()
        KeyboardSwitcher.getInstance().setThemeNeedsReload()
    }
    Column {
        SwitchPreference(name = stringResource(R.string.labs_address_title),
            description = stringResource(R.string.labs_address_hint),
            key = LabsAddress.ENABLED, default = false, onCheckedChange = changed)
        SwitchPreference(name = stringResource(R.string.labs_address_compare),
            description = stringResource(R.string.labs_address_compare_hint),
            key = LabsAddress.COMPARE, default = false, onCheckedChange = changed)
        for (mode in listOf(KeyboardMode.URL, KeyboardMode.EMAIL)) {
            for (arm in AddressArm.entries) {
                val base = counts.base(mode, arm)
                val fields = counts.values[base]
                if (fields == 0L) continue
                val switches = counts.values[base + 1]
                val label = when (arm) {
                    AddressArm.DAILY -> R.string.labs_address_daily
                    AddressArm.OFF -> R.string.labs_address_off
                    AddressArm.ON -> R.string.labs_address_on
                }
                Text(stringResource(R.string.labs_address_result, mode.name, stringResource(label),
                    fields, switches, switches.toDouble() / fields),
                    Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        if (counts.values.any { it > 0 }) {
            Preference(name = stringResource(R.string.labs_address_reset),
                onClick = { LabsAddress.reset(ctx) })
        }
    }
}

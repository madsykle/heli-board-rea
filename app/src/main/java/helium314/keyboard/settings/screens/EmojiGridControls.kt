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
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.GridArm
import helium314.keyboard.latin.LabsEmojiGrid
import helium314.keyboard.latin.R
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.SwitchPreference

@Composable
internal fun EmojiGridControls() {
    if (BuildConfig.BUILD_TYPE != "labs") return
    val context = LocalContext.current
    val totals by LabsEmojiGrid.results.collectAsState()
    LaunchedEffect(context) { LabsEmojiGrid.load(context) }
    SwitchPreference(name = stringResource(R.string.labs_grid_title),
        key = LabsEmojiGrid.PREF, default = false, description = stringResource(R.string.labs_grid_hint),
        onCheckedChange = { LabsEmojiGrid.stop() })
    SwitchPreference(name = stringResource(R.string.labs_grid_compare),
        key = LabsEmojiGrid.COMPARE, default = false, description = stringResource(R.string.labs_grid_compare_hint),
        onCheckedChange = { LabsEmojiGrid.stop() })
    if (totals.values.none { it > 0 }) return
    val times = context.resources.getStringArray(R.array.labs_grid_times)
    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
        for (arm in GridArm.entries) {
            if (totals.opened(arm) == 0L) continue
            val label = when (arm) {
                GridArm.DAILY -> R.string.labs_grid_daily
                GridArm.ORIGINAL -> R.string.labs_grid_original
                GridArm.SEVEN -> R.string.labs_grid_seven
            }
            Text(stringResource(R.string.labs_grid_median, stringResource(label),
                times.getOrNull(totals.medianBin(arm)) ?: "—"), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.labs_grid_results, totals.opened(arm), totals.picked(arm),
                totals.closedEmpty(arm)), style = MaterialTheme.typography.bodySmall)
        }
    }
    Preference(name = stringResource(R.string.labs_grid_reset), onClick = { LabsEmojiGrid.reset(context) })
}

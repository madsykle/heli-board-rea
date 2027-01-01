// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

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
import helium314.keyboard.latin.LabsTrackpadFeedback
import helium314.keyboard.latin.R
import helium314.keyboard.latin.TrackpadOption
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.SwitchPreference

@Composable
internal fun TrackpadFeedbackControls(compare: Boolean) {
    val context = LocalContext.current
    val totals by LabsTrackpadFeedback.results.collectAsState()
    LaunchedEffect(context) { LabsTrackpadFeedback.load(context) }
    for (option in TrackpadOption.entries) {
        val (title, hint) = when (option) {
            TrackpadOption.STEADY -> R.string.labs_steady_title to R.string.labs_steady_hint
            TrackpadOption.CUE -> R.string.labs_cue_title to R.string.labs_cue_hint
            TrackpadOption.FADE -> R.string.labs_trackpad_fade to R.string.labs_trackpad_fade_hint
        }
        SwitchPreference(
            name = stringResource(title), description = stringResource(hint),
            key = option.pref, default = false, onCheckedChange = { LabsTrackpadFeedback.disable() })
        val base = option.ordinal * 6
        if (totals[base] + totals[base + 3] > 0L) {
            Text(if (!compare) stringResource(R.string.labs_trackpad_daily,
                totals[base + 4], totals[base + 3], totals[base + 5])
                else stringResource(R.string.labs_trackpad_result,
                totals[base + 1], totals[base], totals[base + 2],
                totals[base + 4], totals[base + 3], totals[base + 5]),
                Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
    if (totals.any { it > 0L }) Preference(name = stringResource(R.string.labs_trackpad_reset),
        onClick = { LabsTrackpadFeedback.reset(context) })
}

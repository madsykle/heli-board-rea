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
import helium314.keyboard.latin.LabsRelease
import helium314.keyboard.latin.R
import helium314.keyboard.latin.ReleaseMetric
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.SwitchPreference

@Composable
internal fun ReleaseControls(compare: Boolean) {
    val context = LocalContext.current
    val counts by LabsRelease.results.collectAsState()
    LaunchedEffect(context) { LabsRelease.load(context) }
    SwitchPreference(name = stringResource(R.string.labs_release_title),
        description = stringResource(R.string.labs_release_hint), key = LabsRelease.PREF_KEY,
        default = false, onCheckedChange = { if (!it) LabsRelease.disable() })
    if (counts.none { it > 0 }) return
    fun n(metric: ReleaseMetric) = counts[metric.ordinal]
    Text(if (!compare) stringResource(R.string.labs_release_daily, n(ReleaseMetric.FADE_DELETE),
        n(ReleaseMetric.FADE), n(ReleaseMetric.FINISHED), n(ReleaseMetric.INTERRUPTED))
        else stringResource(R.string.labs_release_counts, n(ReleaseMetric.INSTANT_DELETE),
        n(ReleaseMetric.INSTANT), n(ReleaseMetric.FADE_DELETE), n(ReleaseMetric.FADE),
        n(ReleaseMetric.FINISHED), n(ReleaseMetric.INTERRUPTED)),
        Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
    Preference(name = stringResource(R.string.labs_release_reset), onClick = { LabsRelease.reset(context) })
}

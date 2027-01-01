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
import helium314.keyboard.latin.LabsToolbarMotion
import helium314.keyboard.latin.R
import helium314.keyboard.latin.ToolbarMetric
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.SwitchPreference
import java.util.Locale

@Composable
internal fun ToolbarMotionControls(compare: Boolean) {
    val context = LocalContext.current
    val totals by LabsToolbarMotion.results.collectAsState()
    LaunchedEffect(context) { LabsToolbarMotion.load(context) }
    SwitchPreference(name = stringResource(R.string.labs_toolbar_motion_title),
        description = stringResource(R.string.labs_toolbar_motion_hint),
        key = LabsToolbarMotion.PREF_KEY, default = false,
        onCheckedChange = { if (!it) LabsToolbarMotion.disable() })
    if (totals.values.none { it > 0L }) return
    for (reveal in listOf(false, true)) {
        if (!compare && !reveal) continue
        fun n(metric: ToolbarMetric) = totals[reveal, metric]
        val drawn = n(ToolbarMetric.DRAWN)
        val time = if (drawn == 0L) "—"
            else String.format(Locale.US, "%.1f ms", n(ToolbarMetric.DRAW_US) / (1000.0 * drawn))
        val arm = stringResource(if (reveal) R.string.labs_toolbar_reveal else R.string.labs_toolbar_instant)
        Text(stringResource(R.string.labs_toolbar_timing, arm, n(ToolbarMetric.TAPS), time, n(ToolbarMetric.MISSED)),
            Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
    }
    Text(stringResource(R.string.labs_toolbar_outcome, totals[true, ToolbarMetric.COMPLETED],
        totals[true, ToolbarMetric.INTERRUPTED]), Modifier.padding(horizontal = 12.dp),
        style = MaterialTheme.typography.bodySmall)
    Preference(name = stringResource(R.string.labs_toolbar_reset), onClick = { LabsToolbarMotion.reset(context) })
}

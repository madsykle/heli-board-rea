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
import helium314.keyboard.latin.GoMetric
import helium314.keyboard.latin.LabsDimGo
import helium314.keyboard.latin.R
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.SwitchPreference

@Composable
internal fun DimGoControls() {
    if (BuildConfig.BUILD_TYPE != "labs") return
    val ctx = LocalContext.current
    val counts by LabsDimGo.results.collectAsState()
    LaunchedEffect(ctx) { LabsDimGo.load(ctx) }
    Column {
        SwitchPreference(name = stringResource(R.string.labs_dim_go),
            description = stringResource(R.string.labs_dim_go_hint),
            key = LabsDimGo.ENABLED, default = false,
            onCheckedChange = { LabsDimGo.stop(true) })
        for (dim in listOf(false, true)) {
            val fields = counts[dim, GoMetric.FIELDS]
            if (fields == 0L) continue
            val label = stringResource(if (dim) R.string.labs_dim_go_dim else R.string.labs_dim_go_normal)
            Text(stringResource(R.string.labs_dim_go_result, label, counts[dim, GoMetric.EMPTY_PRESSES],
                counts[dim, GoMetric.SHOWN], counts[dim, GoMetric.PRESSES], fields),
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall)
        }
        if (counts.values.any { it > 0 }) {
            Preference(name = stringResource(R.string.labs_dim_go_reset),
                onClick = { LabsDimGo.reset(ctx) })
        }
    }
}

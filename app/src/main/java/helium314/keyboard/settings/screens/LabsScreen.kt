// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.Port
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.LabsDarkStyle
import helium314.keyboard.latin.LabsUpstream
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.GlideArm
import helium314.keyboard.latin.GlideCounts
import helium314.keyboard.latin.GlideFeature
import helium314.keyboard.latin.GlideMetric
import helium314.keyboard.latin.LabsGlide
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.JniUtils
import helium314.keyboard.latin.LabsAutoCorrectCounters
import helium314.keyboard.latin.LabsDimGo
import helium314.keyboard.latin.LabsKeyRendering
import helium314.keyboard.latin.LabsPreview
import helium314.keyboard.latin.LabsRelease
import helium314.keyboard.latin.rateChange
import helium314.keyboard.latin.LabsToolbarMotion
import helium314.keyboard.latin.LabsTrackpadFeedback
import helium314.keyboard.latin.RefinementMode
import helium314.keyboard.latin.LabsUrlStrip
import helium314.keyboard.latin.PreviewCounts
import helium314.keyboard.latin.PreviewMetric
import helium314.keyboard.latin.LabsKeyBoost
import helium314.keyboard.latin.LabsLearning
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import helium314.keyboard.latin.LabsShadowEval
import helium314.keyboard.latin.LabsShadowEval.Metric
import helium314.keyboard.latin.LabsShadowEval.ModelStatus
import helium314.keyboard.latin.LabsSpaceTrackpad
import helium314.keyboard.latin.LabsStrip
import helium314.keyboard.latin.LabsSuggestionOrder
import helium314.keyboard.latin.LabsSuggestionOrder.Metric as OrderMetric
import helium314.keyboard.latin.LabsTouchOffset
import helium314.keyboard.latin.LabsUndoStats
import helium314.keyboard.latin.R
import helium314.keyboard.latin.StripCounts
import helium314.keyboard.latin.StripFeature
import helium314.keyboard.latin.StripMetric
import helium314.keyboard.latin.TouchArm
import helium314.keyboard.latin.TouchMetrics
import helium314.keyboard.latin.TouchOffsetBucket
import helium314.keyboard.latin.TouchResults
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.SearchSettingsScreen
import helium314.keyboard.settings.preferences.ListPreference
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.PreferenceCategory
import helium314.keyboard.settings.preferences.SwitchPreference
import java.util.Locale

/**
 * Labs build only: experimental switches and the persisted counters of the predicted-key boost
 * and the prediction shadow evaluation.
 *
 * The screen is only reachable from Advanced settings when [LabsKeyBoost.isLabsBuild] is true.
 * Measurement counters are separate from the optional private vocabulary.
 */
@Composable
fun LabsScreen(
    onClickBack: () -> Unit,
) {
    val stats by LabsKeyBoost.stats.collectAsState()
    val shadowStats by LabsShadowEval.stats.collectAsState()
    val orderStats by LabsSuggestionOrder.stats.collectAsState()
    val strip by LabsStrip.results.collectAsState()
    val undo by LabsUndoStats.results.collectAsState()
    val glide by LabsGlide.results.collectAsState()
    val preview by LabsPreview.results.collectAsState()
    val rendering by LabsKeyRendering.results.collectAsState()
    val urlHeight by LabsUrlStrip.results.collectAsState()
    val trial by LabsTouchOffset.results.collectAsState()
    val touchStats by LabsTouchOffset.stats.collectAsState()
    val autoCorrectStats by LabsAutoCorrectCounters.stats.collectAsState()
    val modelStatus by LabsShadowEval.status.collectAsState()
    val ctx = LocalContext.current
    var compareRefinements by remember(ctx) { mutableStateOf(ctx.prefs().getBoolean(RefinementMode.COMPARE, false)) }
    var wideReturn by remember(ctx) { mutableStateOf(ctx.prefs().getBoolean(LabsDarkStyle.WIDE_RETURN, false)) }
    var darkStyle by remember(ctx) { mutableStateOf(ctx.prefs().getBoolean(LabsDarkStyle.PREF_KEY, false)) }
    var compareGlide by remember(ctx) { mutableStateOf(ctx.prefs().getBoolean(LabsGlide.COMPARE, false)) }
    var compareStrip by remember(ctx) { mutableStateOf(ctx.prefs().getBoolean(LabsStrip.PREF_COMPARE, false)) }
    val orderSetting = remember(ctx) {
        Setting(ctx, LabsSuggestionOrder.PREF_KEY, R.string.labs_model_suggestion_order) { }
    }
    val orderItems = listOf(
        stringResource(R.string.labs_model_suggestion_order_off) to LabsSuggestionOrder.MODE_OFF,
        stringResource(R.string.labs_model_suggestion_order_on) to LabsSuggestionOrder.MODE_ON,
        stringResource(R.string.labs_model_suggestion_order_ab) to LabsSuggestionOrder.MODE_AB,
    )
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) LabsShadowEval.importModel(ctx, uri)
    }
    val exportLauncher = if (LabsShadowEval.isLabsBuild) {
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            val app = ctx.applicationContext
            LabsShadowEval.exportModel(app, uri) { bytes ->
                val message = if (bytes == null) app.getString(R.string.labs_shadow_model_export_error)
                    else app.getString(R.string.labs_shadow_model_exported, bytes)
                Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
            }
        }
    } else null
    LaunchedEffect(Unit) {
        LabsKeyBoost.load(ctx)
        LabsShadowEval.load(ctx)
        LabsSuggestionOrder.load(ctx)
        LabsLearning.load(ctx)
        LabsSpaceTrackpad.load(ctx)
        LabsTouchOffset.load(ctx)
        LabsStrip.load(ctx)
        LabsUndoStats.load(ctx)
        LabsGlide.load(ctx)
        LabsPreview.load(ctx)
        LabsKeyRendering.load(ctx)
        LabsUrlStrip.load(ctx)
        LabsAutoCorrectCounters.load(ctx)
    }
    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = stringResource(R.string.labs_settings_title),
        settings = emptyList()
    ) {
        LazyColumn {
            item { PreferenceCategory(stringResource(R.string.labs_section_typing)) }
            item {
                SwitchPreference(
                    name = stringResource(R.string.labs_predicted_key_boost),
                    key = LabsKeyBoost.PREF_KEY,
                    default = false,
                    description = stringResource(R.string.labs_predicted_key_boost_summary)
                )
            }
            item {
                SwitchPreference(
                    name = stringResource(R.string.labs_space_trackpad),
                    key = LabsSpaceTrackpad.PREF_KEY,
                    default = false,
                    description = stringResource(R.string.labs_space_trackpad_summary),
                    onCheckedChange = { LabsSpaceTrackpad.load(ctx, force = true) }
                )
            }
            item {
                SwitchPreference(
                    name = stringResource(R.string.labs_touch_correction),
                    key = LabsTouchOffset.PREF_KEY,
                    default = false,
                    description = stringResource(R.string.labs_touch_correction_summary),
                    onCheckedChange = { if (!it) LabsTouchOffset.disableTrial() }
                )
            }
            if (BuildConfig.BUILD_TYPE == "labs") {
                item {
                    SwitchPreference(name = stringResource(R.string.labs_dark_style),
                        key = LabsDarkStyle.PREF_KEY, default = false,
                        description = stringResource(R.string.labs_dark_style_hint),
                        onCheckedChange = {
                            darkStyle = it
                            KeyboardSwitcher.getInstance().setThemeNeedsReload()
                        })
                }
                item {
                    SwitchPreference(name = stringResource(R.string.labs_wide_return),
                        key = LabsDarkStyle.WIDE_RETURN, default = false,
                        description = stringResource(R.string.labs_wide_return_hint),
                        onCheckedChange = {
                            wideReturn = it
                            KeyboardSwitcher.getInstance().setThemeNeedsReload()
                        })
                    if (darkStyle && wideReturn) LabsDarkStyle.returnWidths?.let {
                        Text(stringResource(R.string.labs_return_widths, it.original, it.adjusted, it.target),
                            Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
                item {
                    SwitchPreference(name = stringResource(R.string.labs_compare_refinements),
                        key = RefinementMode.COMPARE, default = false,
                        description = stringResource(R.string.labs_compare_refinements_hint),
                        onCheckedChange = {
                            compareRefinements = it
                            LabsPreview.load(ctx)
                            LabsKeyRendering.load(ctx)
                            LabsRelease.load(ctx)
                            LabsToolbarMotion.load(ctx)
                            LabsTrackpadFeedback.load(ctx)
                            LabsUrlStrip.load(ctx)
                            LabsDimGo.load(ctx)
                        })
                }
                item {
                    SwitchPreference(name = stringResource(R.string.labs_preview_title),
                        key = LabsPreview.PREF_KEY, default = false,
                        description = stringResource(R.string.labs_preview_hint),
                        onCheckedChange = { if (!it) LabsPreview.disable() })
                }
                // Keep the switches above both sets of results as their heights change.
                item {
                    SwitchPreference(name = stringResource(R.string.labs_key_render),
                        key = LabsKeyRendering.PREF_KEY, default = false,
                        description = stringResource(R.string.labs_key_render_hint),
                        onCheckedChange = { if (!it) LabsKeyRendering.disable() })
                    for (band in listOf(false, true)) {
                        val draws = rendering[band, PreviewMetric.GRID_DRAWS]
                        val label = stringResource(if (band) R.string.labs_key_render_band
                            else R.string.labs_key_render_original)
                        if (draws == 0L) {
                            if (compareRefinements && rendering[!band, PreviewMetric.GRID_DRAWS] > 0L)
                                Text(stringResource(R.string.labs_key_render_empty, label),
                                    Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
                            continue
                        }
                        val mean = rendering[band, PreviewMetric.GRID_NS] / 1_000_000.0 / draws
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                            Text(stringResource(R.string.labs_key_render_result, label, draws,
                                String.format(Locale.US, "%.2f", mean)), style = MaterialTheme.typography.titleSmall)
                            if (compareRefinements) Text(stringResource(R.string.labs_key_render_fields,
                                rendering[band, PreviewMetric.GRID_FIELDS]), style = MaterialTheme.typography.bodySmall)
                            WindowFrameResults(rendering, band)
                        }
                    }
                }
                if (rendering.values.any { it > 0 }) item {
                    Preference(name = stringResource(R.string.labs_key_render_reset),
                        onClick = { LabsKeyRendering.reset(ctx) })
                }
                if (preview.values.any { it > 0 }) item {
                    Text(stringResource(R.string.labs_preview_timings),
                        Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.titleSmall)
                    PreviewResults(preview)
                    Preference(name = stringResource(R.string.labs_preview_reset),
                        onClick = { LabsPreview.reset(ctx) })
                }
                item { ReleaseControls(compareRefinements) }
                item { TrackpadFeedbackControls(compareRefinements) }
                item { ToolbarMotionControls(compareRefinements) }
                item { AddressControls() }
                item { DimGoControls() }
                item {
                    SwitchPreference(name = stringResource(R.string.labs_url_strip),
                        key = LabsUrlStrip.PREF, default = false,
                        description = stringResource(R.string.labs_url_strip_hint),
                        onCheckedChange = { if (!it) LabsUrlStrip.disable() })
                    for (i in listOf(0, 2)) {
                        val fields = urlHeight[i]
                        if (fields > 0L) Text(stringResource(R.string.labs_url_strip_height,
                            stringResource(if (i == 0) R.string.labs_url_full else R.string.labs_url_compact),
                            fields, urlHeight[i + 1] / fields), Modifier.padding(horizontal = 12.dp),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (urlHeight.any { it > 0L }) Preference(name = stringResource(R.string.labs_url_strip_reset),
                        onClick = { LabsUrlStrip.reset(ctx) })
                }
                item { EmojiGridControls() }
                item { EmojiNavigationControls() }
                item { PreferenceCategory(stringResource(R.string.labs_upstream)) }
                for (port in Port.entries) item {
                    val details = when (port) {
                        Port.PANELS -> stringResource(port.hint, port.meanMillis(0), port[0],
                            port.meanMillis(2), port[2], port.meanMillis(4), port[4])
                        Port.WORDS, Port.HISTORY, Port.EMOJI ->
                            stringResource(port.hint, port[0], port[1], port[2], port[3])
                        Port.EDGES -> stringResource(port.hint, port[0], port[1])
                        Port.REFRESH -> stringResource(port.hint, port.meanMillis(0), port[0],
                            port[4], port.meanMillis(2), port[2], port[5])
                    }
                    SwitchPreference(name = stringResource(port.title), key = port.key,
                        default = false, description = details,
                        onCheckedChange = {
                            if (port == Port.PANELS) KeyboardSwitcher.getInstance().setThemeNeedsReload()
                        })
                }
                item {
                    SwitchPreference(name = stringResource(R.string.labs_unique_glide),
                        key = LabsUpstream.GLIDE, default = false,
                        description = stringResource(R.string.labs_unique_glide_hint,
                            LabsUpstream.glideDuplicates.get(), LabsUpstream.glideLists.get()))
                }
                item {
                    SwitchPreference(name = stringResource(R.string.labs_more_recents),
                        key = LabsUpstream.RECENTS, default = false,
                        description = stringResource(R.string.labs_more_recents_hint,
                            LabsUpstream.extraRecents))
                }
                item {
                    SwitchPreference(name = stringResource(R.string.labs_close_target),
                        key = LabsUpstream.CLOSE, default = false,
                        description = stringResource(R.string.labs_close_target_hint))
                    LabsUpstream.closeSize?.let {
                        Text(stringResource(R.string.labs_close_target_size, it.original, it.width, it.height),
                            Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
                item {
                    SwitchPreference(name = stringResource(R.string.labs_restore_split),
                        key = LabsUpstream.SPLIT, default = false,
                        description = stringResource(R.string.labs_restore_split_hint,
                            LabsUpstream.restoredSplits),
                        onCheckedChange = { KeyboardSwitcher.getInstance().setThemeNeedsReload() })
                }
            }
            item { PreferenceCategory(stringResource(R.string.labs_strip_title)) }
            item {
                Text(stringResource(if (compareStrip) R.string.labs_strip_metrics else R.string.labs_strip_hint),
                    Modifier.padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.bodyMedium)
            }
            item {
                SwitchPreference(name = stringResource(R.string.labs_strip_compare),
                    key = LabsStrip.PREF_COMPARE, default = false,
                    description = stringResource(R.string.labs_strip_compare_hint),
                    onCheckedChange = {
                        compareStrip = it
                        LabsStrip.stop()
                    })
            }
            for (feature in StripFeature.entries) {
                item {
                    val (title, summary) = when (feature) {
                        StripFeature.ROLES -> R.string.labs_strip_roles to R.string.labs_strip_roles_hint
                        StripFeature.WIDTHS -> R.string.labs_strip_widths to R.string.labs_strip_widths_hint
                        StripFeature.PILL -> R.string.labs_strip_pill to R.string.labs_strip_pill_hint
                        StripFeature.REVEAL -> R.string.labs_strip_reveal to R.string.labs_strip_reveal_hint
                    }
                    SwitchPreference(name = stringResource(title), key = feature.key, default = false,
                        description = stringResource(summary), onCheckedChange = { LabsStrip.stop() })
                    if (compareStrip) StripComparison(feature, strip)
                    else Text(stringResource(R.string.labs_strip_shown, strip.alwaysOnRuns(feature)),
                        Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                SwitchPreference(name = stringResource(R.string.labs_overflow_slide),
                    key = LabsStrip.PREF_OVERFLOW, default = false,
                    description = stringResource(R.string.labs_overflow_slide_hint),
                    onCheckedChange = { LabsStrip.stop() })
                val hits = strip.overflow
                Text(stringResource(R.string.labs_overflow_slide_hits, hits.slides, hits.original, hits.aligned),
                    Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
            }
            item {
                Preference(name = stringResource(R.string.labs_strip_reset),
                    onClick = { LabsStrip.reset(ctx) })
            }
            if (BuildConfig.BUILD_TYPE == "labs") {
                item {
                    SwitchPreference(name = stringResource(R.string.labs_undo_title),
                        key = LabsUndoStats.PREF_KEY, default = false,
                        description = stringResource(R.string.labs_undo_hint))
                    UndoResults(undo)
                }
                if (undo.eligible > 0L) item {
                    Preference(name = stringResource(R.string.labs_undo_reset),
                        onClick = { LabsUndoStats.reset(ctx) })
                }
                item {
                    PreferenceCategory(stringResource(R.string.labs_glide_title))
                    val status = when {
                        !JniUtils.sHaveGestureLib -> R.string.labs_glide_missing
                        !Settings.getValues().mGestureInputEnabled -> R.string.labs_glide_disabled
                        else -> R.string.labs_glide_ready
                    }
                    Text(stringResource(status), Modifier.padding(horizontal = 12.dp),
                        style = MaterialTheme.typography.bodySmall)
                }
                for (feature in GlideFeature.entries) {
                    item {
                        val trail = feature == GlideFeature.TRAIL
                        SwitchPreference(
                            name = stringResource(if (trail) R.string.labs_glide_trail else R.string.labs_glide_center),
                            key = feature.key, default = false, onCheckedChange = { LabsGlide.stop() },
                            description = stringResource(if (trail) R.string.labs_glide_trail_hint
                                else R.string.labs_glide_center_hint))
                        GlideResults(feature, glide, compareGlide)
                    }
                }
                item {
                    SwitchPreference(name = stringResource(R.string.labs_glide_compare),
                        key = LabsGlide.COMPARE, default = false,
                        description = stringResource(R.string.labs_glide_compare_hint),
                        onCheckedChange = { compareGlide = it; LabsGlide.stop() })
                }
                if (glide.values.any { it > 0 }) item {
                    Preference(name = stringResource(R.string.labs_glide_reset),
                        onClick = { LabsGlide.reset(ctx) })
                }
            }
            item { PreferenceCategory(stringResource(R.string.labs_section_counters)) }
            if (BuildConfig.BUILD_TYPE == "labs" && darkStyle && LabsDarkStyle.measuredEdges == 2) {
                item {
                    Text(stringResource(R.string.labs_dark_alignment, LabsDarkStyle.originalError,
                        LabsDarkStyle.refinedError, LabsDarkStyle.originalCapError,
                        LabsDarkStyle.refinedCapError), Modifier.padding(horizontal = 12.dp),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            if (BuildConfig.BUILD_TYPE == "labs" && darkStyle) LabsDarkStyle.lastAutofillFit?.let { fit ->
                item {
                    Text(stringResource(R.string.labs_autofill_width, fit.originalExcess, fit.measuredExcess),
                        Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
            item { CounterPreference(R.string.labs_counter_total_taps, stats.totalTaps) }
            item { CounterPreference(R.string.labs_counter_target_present, stats.tapsWithTarget) }
            item { CounterPreference(R.string.labs_counter_boosted_taps, stats.boostedTaps) }
            item { CounterPreference(R.string.labs_counter_unboosted_taps, stats.unboostedTaps) }
            item { CounterPreference(R.string.labs_counter_boosted_deleted, stats.boostedTapsDeleted) }
            item { CounterPreference(R.string.labs_counter_plain_deleted, stats.plainTapsDeleted) }
            item {
                Preference(
                    name = stringResource(R.string.labs_counter_reset),
                    onClick = { LabsKeyBoost.resetStats(ctx) }
                )
            }

            item { PreferenceCategory(stringResource(R.string.labs_section_prediction_shadow)) }
            item {
                SwitchPreference(
                    name = stringResource(R.string.labs_prediction_shadow_mode),
                    key = LabsShadowEval.PREF_KEY,
                    default = false,
                    description = stringResource(R.string.labs_prediction_shadow_summary),
                    onCheckedChange = { LabsShadowEval.onEnabledChanged(ctx, it) }
                )
            }
            item {
                Preference(
                    name = stringResource(R.string.labs_shadow_model),
                    onClick = {}
                ) {
                    Text(text = modelStatusText(modelStatus))
                }
            }
            item {
                Preference(
                    name = stringResource(R.string.labs_shadow_model_import),
                    onClick = { importLauncher.launch(arrayOf("*/*")) }
                )
            }
            if (exportLauncher != null) item {
                val loaded = modelStatus is ModelStatus.Loaded
                Text(
                    text = stringResource(R.string.labs_shadow_model_export),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth()
                        .clickable(enabled = loaded) {
                            try {
                                exportLauncher.launch("model.txt")
                            } catch (_: RuntimeException) {
                                Toast.makeText(ctx, R.string.labs_shadow_model_export_error, Toast.LENGTH_SHORT).show()
                            }
                        }
                        .alpha(if (loaded) 1f else 0.38f)
                        .padding(vertical = 10.dp, horizontal = 12.dp)
                )
            }
            item {
                Preference(
                    name = stringResource(R.string.labs_shadow_model_delete),
                    onClick = { LabsShadowEval.deleteModel(ctx) }
                )
            }

            item {
                ShadowStatsGroup(
                    title = R.string.labs_shadow_prefix1_all,
                    words = shadowStats[Metric.P1_ALL_WORDS],
                    modelHits = shadowStats[Metric.P1_ALL_MODEL_HITS],
                    heliHits = shadowStats[Metric.P1_ALL_HELI_HITS]
                )
            }
            item {
                ShadowStatsGroup(
                    title = R.string.labs_shadow_prefix1_typed,
                    words = shadowStats[Metric.P1_TYPED_WORDS],
                    modelHits = shadowStats[Metric.P1_TYPED_MODEL_HITS],
                    heliHits = shadowStats[Metric.P1_TYPED_HELI_HITS]
                )
            }
            item {
                ShadowStatsGroup(
                    title = R.string.labs_shadow_prefix2_all,
                    words = shadowStats[Metric.P2_ALL_WORDS],
                    modelHits = shadowStats[Metric.P2_ALL_MODEL_HITS],
                    heliHits = shadowStats[Metric.P2_ALL_HELI_HITS]
                )
            }
            item {
                ShadowStatsGroup(
                    title = R.string.labs_shadow_prefix2_typed,
                    words = shadowStats[Metric.P2_TYPED_WORDS],
                    modelHits = shadowStats[Metric.P2_TYPED_MODEL_HITS],
                    heliHits = shadowStats[Metric.P2_TYPED_HELI_HITS]
                )
            }
            item {
                Preference(
                    name = stringResource(R.string.labs_shadow_reset),
                    onClick = { LabsShadowEval.resetStats(ctx) }
                )
            }

            item { PreferenceCategory(stringResource(R.string.labs_section_model_order)) }
            item {
                ListPreference(
                    setting = orderSetting,
                    items = orderItems,
                    default = LabsSuggestionOrder.MODE_AB,
                    onDefault = { },
                    onChanged = { LabsSuggestionOrder.onModeChanged(ctx, it) }
                )
            }
            item { OrderComparison(orderStats) }
            if (BuildConfig.BUILD_TYPE == "labs") item { LearningControls() }
            item {
                OrderStatsGroup(
                    title = R.string.labs_order_off_prefix1,
                    words = orderStats[OrderMetric.OFF_P1_WORDS],
                    firstHits = orderStats[OrderMetric.OFF_P1_FIRST],
                    anyHits = orderStats[OrderMetric.OFF_P1_ANY]
                )
            }
            item {
                OrderStatsGroup(
                    title = R.string.labs_order_off_prefix2,
                    words = orderStats[OrderMetric.OFF_P2_WORDS],
                    firstHits = orderStats[OrderMetric.OFF_P2_FIRST],
                    anyHits = orderStats[OrderMetric.OFF_P2_ANY]
                )
            }
            item {
                OrderStatsGroup(
                    title = R.string.labs_order_on_prefix1,
                    words = orderStats[OrderMetric.ON_P1_WORDS],
                    firstHits = orderStats[OrderMetric.ON_P1_FIRST],
                    anyHits = orderStats[OrderMetric.ON_P1_ANY]
                )
            }
            item {
                OrderStatsGroup(
                    title = R.string.labs_order_on_prefix2,
                    words = orderStats[OrderMetric.ON_P2_WORDS],
                    firstHits = orderStats[OrderMetric.ON_P2_FIRST],
                    anyHits = orderStats[OrderMetric.ON_P2_ANY]
                )
            }
            item {
                Preference(
                    name = stringResource(R.string.labs_order_reset),
                    onClick = { LabsSuggestionOrder.resetStats(ctx) }
                )
            }

            val touchRows = intArrayOf(
                R.string.labs_touch_row_top,
                R.string.labs_touch_row_middle,
                R.string.labs_touch_row_bottom,
            )
            val touchColumns = intArrayOf(
                R.string.labs_touch_col_left,
                R.string.labs_touch_col_center,
                R.string.labs_touch_col_right,
            )
            item { PreferenceCategory(stringResource(R.string.labs_touch_trial)) }
            item {
                Text(
                    text = stringResource(R.string.labs_touch_trial_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
            item { TouchSummary(trial, touchRows) }
            item { TouchComparison(stringResource(R.string.labs_touch_total), trial) }
            for (row in 0..2) {
                for (column in 0..2) {
                    item {
                        TouchComparison(
                            stringResource(touchRows[row]) + " · " + stringResource(touchColumns[column]),
                            trial, row * 3 + column
                        )
                    }
                }
            }
            item {
                Preference(
                    name = stringResource(R.string.labs_touch_trial_reset),
                    onClick = { LabsTouchOffset.resetTrial(ctx) }
                )
            }

            item { PreferenceCategory(stringResource(R.string.labs_section_touch_offset)) }
            item {
                Preference(
                    name = stringResource(R.string.labs_touch_offset_hint),
                    onClick = {}
                )
            }
            for (row in 0..2) {
                for (column in 0..2) {
                    item {
                        TouchBucketPreference(
                            name = stringResource(touchRows[row]) + " \u00b7 " +
                                    stringResource(touchColumns[column]),
                            bucket = touchStats.bucket(row * 3 + column)
                        )
                    }
                }
            }
            item {
                Preference(
                    name = stringResource(R.string.labs_touch_offset_reset),
                    onClick = { LabsTouchOffset.resetStats(ctx) }
                )
            }

            item { PreferenceCategory(stringResource(R.string.labs_section_autocorrect)) }
            item { CounterPreference(R.string.labs_autocorrect_events, autoCorrectStats.events) }
            item { CounterPreference(R.string.labs_autocorrect_reverted, autoCorrectStats.reverted) }
            item { CounterPreference(R.string.labs_autocorrect_kept, autoCorrectStats.kept) }
            item {
                AutoCorrectGroup(
                    title = R.string.labs_autocorrect_reverted_group,
                    total = autoCorrectStats.reverted,
                    match = autoCorrectStats.revertedMatch,
                    differ = autoCorrectStats.revertedDiffer,
                    noOpinion = autoCorrectStats.revertedNoOpinion
                )
            }
            item {
                AutoCorrectGroup(
                    title = R.string.labs_autocorrect_kept_group,
                    total = autoCorrectStats.kept,
                    match = autoCorrectStats.keptMatch,
                    differ = autoCorrectStats.keptDiffer,
                    noOpinion = autoCorrectStats.keptNoOpinion
                )
            }
            item {
                Preference(
                    name = stringResource(R.string.labs_autocorrect_reset),
                    onClick = { LabsAutoCorrectCounters.resetStats(ctx) }
                )
            }
        }
    }
}

@Composable
private fun modelStatusText(status: ModelStatus): String = when (status) {
    ModelStatus.None -> stringResource(R.string.labs_shadow_model_none)
    is ModelStatus.Loaded -> stringResource(R.string.labs_shadow_model_loaded, status.lines)
}

@Composable
private fun ShadowStatsGroup(
    @StringRes title: Int,
    words: Int,
    modelHits: Int,
    heliHits: Int,
) {
    Column {
        PreferenceCategory(stringResource(title))
        CounterPreference(R.string.labs_shadow_words, words)
        HitPreference(R.string.labs_shadow_model_hits, modelHits, words)
        HitPreference(R.string.labs_shadow_heli_hits, heliHits, words)
    }
}

private fun signedChange(value: Double?): String = when {
    value == null -> "—"
    value == 0.0 -> "0.0"
    kotlin.math.abs(value) < 0.05 -> if (value > 0) "↑ <0.1" else "↓ <0.1"
    else -> String.format(Locale.US, "%+.1f", value)
}

@Composable
private fun LearningControls() {
    val ctx = LocalContext.current
    val stats by LabsLearning.results.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    Column {
        SwitchPreference(name = stringResource(R.string.labs_learning_title), key = LabsLearning.PREF,
            default = false, description = stringResource(R.string.labs_learning_hint),
            onCheckedChange = { if (!it) LabsLearning.disable() })
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.labs_learning_size, stats.vocabulary, stats.phrases),
                style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.labs_learning_scores, stats.evaluated, stats.baseline,
                stats.adaptive, stats.changed), style = MaterialTheme.typography.bodyMedium)
            if (stats.error) Text(stringResource(R.string.labs_learning_error),
                color = MaterialTheme.colorScheme.error)
        }
        Preference(name = stringResource(R.string.labs_learning_clear), onClick = { confirm = true })
    }
    if (confirm) ConfirmationDialog(
        onDismissRequest = { confirm = false },
        onConfirmed = { LabsLearning.clear(ctx) },
        title = { Text(stringResource(R.string.labs_learning_clear)) },
        content = { Text(stringResource(R.string.labs_learning_confirm)) },
        confirmButtonText = stringResource(R.string.labs_learning_delete))
}

@Composable
private fun OrderComparison(stats: LabsSuggestionOrder.Stats) {
    val counts = stats.randomized
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(stringResource(R.string.labs_order_comparison), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.labs_order_comparison_hint), style = MaterialTheme.typography.bodySmall)
        for (prefix in 1..2) {
            val off = if (prefix == 1) OrderMetric.OFF_P1_WORDS.ordinal else OrderMetric.OFF_P2_WORDS.ordinal
            val on = if (prefix == 1) OrderMetric.ON_P1_WORDS.ordinal else OrderMetric.ON_P2_WORDS.ordinal
            fun delta(offset: Int) = signedChange(rateChange(
                counts[off + offset].toLong(), counts[off].toLong(),
                counts[on + offset].toLong(), counts[on].toLong(), 100.0))
            Text(stringResource(if (prefix == 1) R.string.labs_order_one else R.string.labs_order_two,
                counts[off], counts[on]), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.labs_order_delta, delta(1), delta(2)),
                style = MaterialTheme.typography.bodyMedium)
        }
        Text(stringResource(R.string.labs_order_history), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun OrderStatsGroup(
    @StringRes title: Int,
    words: Int,
    firstHits: Int,
    anyHits: Int,
) {
    Column(Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.labelLarge)
        if (words == 0) {
            Text(stringResource(R.string.labs_order_empty), style = MaterialTheme.typography.bodySmall)
        } else {
            Text(stringResource(R.string.labs_order_hits, hitText(firstHits, words), hitText(anyHits, words)),
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PreviewResults(counts: PreviewCounts) {
    for (single in listOf(false, true)) {
        fun n(metric: PreviewMetric) = counts[single, metric]
        val reused = n(PreviewMetric.REUSED)
        val created = n(PreviewMetric.NEW)
        val frames = n(PreviewMetric.WARM)
        val dropped = n(PreviewMetric.REPORTS_LOST)
        if (reused + created + frames + dropped == 0L) continue
        fun mean(total: Long, count: Long) = if (count == 0L) "—"
            else String.format(Locale.US, "%.2f", total / 1000.0 / count)
        val label = stringResource(if (single) R.string.labs_preview_once else R.string.labs_preview_twice)
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            Text(stringResource(R.string.labs_preview_setup, label, reused,
                mean(n(PreviewMetric.SETUP_US), reused)), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.labs_preview_new, created, mean(n(PreviewMetric.NEW_SETUP_US), created)),
                style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.labs_preview_draw, mean(n(PreviewMetric.DRAW_US), n(PreviewMetric.DRAWN)),
                n(PreviewMetric.DRAWN), n(PreviewMetric.MISSED)), style = MaterialTheme.typography.bodySmall)
            val fast = n(PreviewMetric.INPUT_FAST)
            val mid = n(PreviewMetric.INPUT_MID)
            val slow = n(PreviewMetric.INPUT_SLOW)
            val taps = fast + mid + slow
            Text(if (taps == 0L) stringResource(R.string.labs_input_unavailable)
                else stringResource(R.string.labs_input_draw,
                    String.format(Locale.US, "%.1f", n(PreviewMetric.INPUT_MS).toDouble() / taps),
                    fast, mid, slow), style = MaterialTheme.typography.bodySmall)
            WindowFrameResults(counts, single)
        }
    }
}

@Composable
private fun WindowFrameResults(counts: PreviewCounts, arm: Boolean) {
    fun n(metric: PreviewMetric) = counts[arm, metric]
    val frames = n(PreviewMetric.WARM)
    val dropped = n(PreviewMetric.REPORTS_LOST)
    if (frames == 0L) {
        Text(stringResource(R.string.labs_frames_unavailable), style = MaterialTheme.typography.bodySmall)
    } else {
        val low = n(PreviewMetric.MIN_HZ)
        val high = n(PreviewMetric.MAX_HZ)
        val hz = if (low == high) "$low" else "$low–$high"
        fun share(metric: PreviewMetric) = String.format(Locale.US, "%.1f%%", 100.0 * n(metric) / frames)
        Text(stringResource(R.string.labs_frame_budget, frames, hz, share(PreviewMetric.OVER_ONE),
            share(PreviewMetric.OVER_TWO)), style = MaterialTheme.typography.bodySmall)
    }
    if (dropped > 0) Text(stringResource(R.string.labs_frame_reports, dropped),
        style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun GlideResults(feature: GlideFeature, counts: GlideCounts, compare: Boolean) {
    for (arm in GlideArm.entries) {
        if ((arm == GlideArm.DAILY) == compare) continue
        fun n(metric: GlideMetric) = counts[feature, arm, metric]
        val starts = n(GlideMetric.STARTS)
        if (starts == 0L) continue
        val label = when (arm) {
            GlideArm.DAILY -> R.string.labs_glide_daily
            GlideArm.ON -> R.string.labs_glide_on
            GlideArm.OFF -> R.string.labs_glide_off
        }
        val trail = feature == GlideFeature.TRAIL
        val hits = n(if (trail) GlideMetric.TRAILS else GlideMetric.CENTERED)
        val total = if (trail) starts else n(GlideMetric.LIVE)
        val rate = if (total == 0L) "—" else String.format(Locale.US, "%.1f%%", hits * 100.0 / total)
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            Text(stringResource(if (trail) R.string.labs_glide_drawn else R.string.labs_glide_shown,
                stringResource(label), hits, total, rate), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.labs_glide_totals, starts, n(GlideMetric.CANCELS),
                n(GlideMetric.FINISHED), n(GlideMetric.DELETES)), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun UndoResults(counts: LabsUndoStats.Counts) {
    val rate = if (counts.eligible == 0L) "—"
        else String.format(Locale.US, "%.1f%%", counts.applied * 100.0 / counts.eligible)
    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(stringResource(R.string.labs_undo_rate, rate), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.labs_undo_opportunities, counts.eligible, counts.offers, counts.shown),
            style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.labs_undo_outcomes, counts.taps, counts.blocked, counts.applied),
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun StripComparison(feature: StripFeature, counts: StripCounts) {
    val pill = feature == StripFeature.PILL
    fun count(on: Boolean, metric: StripMetric) = counts.values[counts.base(feature, on) + metric.ordinal]
    fun rate(n: Long, total: Long) = if (total == 0L) "—" else String.format(Locale.US, "%.1f%%", n * 100.0 / total)
    fun primary(on: Boolean): Double? {
        val runs = count(on, StripMetric.RUNS)
        if (runs == 0L) return null
        val n = if (pill) count(on, StripMetric.REVERTS) else
            count(on, StripMetric.PICKS) - count(on, StripMetric.DELETES)
        return n * 100.0 / runs
    }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
        val control = primary(false)
        val changed = primary(true)
        val delta = if (control == null || changed == null) "—" else
            String.format(Locale.US, "%+.1f", changed - control)
        Text((if (pill) "Reverts" else "Kept picks") + " per 100 runs · Δ $delta",
            style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (on in listOf(false, true)) {
                fun n(metric: StripMetric) = count(on, metric)
                val runs = n(StripMetric.RUNS)
                val picks = n(StripMetric.PICKS)
                val deletes = n(StripMetric.DELETES)
                val reverts = n(StripMetric.REVERTS)
                val corrections = n(StripMetric.CORRECTIONS)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(if (on) R.string.labs_strip_on else R.string.labs_touch_control),
                        color = MaterialTheme.colorScheme.secondary)
                    Text(buildString {
                        append("${n(StripMetric.FIELDS)} fields · $runs runs")
                        if (runs == 0L) return@buildString
                        append("\n$picks picks · ${n(StripMetric.LITERALS)} literal")
                        append("\n$deletes deletes · ${rate(deletes, picks)}")
                        if (pill) {
                            append("\n$corrections corrections")
                            append("\n$reverts reverts · ${rate(reverts, runs)} of runs")
                        } else {
                            append("\nKept · ${rate(picks - deletes, runs)} of runs")
                            if (feature == StripFeature.REVEAL) return@buildString
                            fun hits(prefix: Int, total: Long, center: Long, any: Long) {
                                append("\n$prefix · $total · ${rate(center, total)} / ${rate(any, total)}")
                            }
                            hits(1, n(StripMetric.PREFIX_ONE), n(StripMetric.CENTER_ONE), n(StripMetric.ANY_ONE))
                            hits(2, n(StripMetric.PREFIX_TWO), n(StripMetric.CENTER_TWO), n(StripMetric.ANY_TWO))
                        }
                    }, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun TouchSummary(results: TouchResults, rows: IntArray) {
    val control = results.metrics(TouchArm.CONTROL)
    val corrected = results.metrics(TouchArm.CORRECTED)
    val deletes = rateChange(control.deletes, control.taps, corrected.deletes, corrected.taps, 1000.0)
    val reverts = rateChange(control.reverts, control.corrections, corrected.reverts, corrected.corrections, 100.0)
    fun dy(arm: TouchArm, row: Int): String {
        val m = results.row(arm, row)
        return if (m.taps == 0L) "—" else String.format(Locale.US, "%+.1f", m.sumDy.toDouble() / m.taps)
    }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.labs_touch_change), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.labs_touch_delta, signedChange(deletes), signedChange(reverts)),
            style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.labs_touch_row_means), style = MaterialTheme.typography.labelLarge)
        for (row in rows.indices) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(rows[row]), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.labs_touch_row_change, dy(TouchArm.CONTROL, row),
                    dy(TouchArm.CORRECTED, row)), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun TouchComparison(name: String, results: TouchResults, bucket: Int? = null) {
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(name, style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (arm in TouchArm.entries) {
                val title = if (arm == TouchArm.CONTROL) R.string.labs_touch_control
                    else R.string.labs_touch_corrected
                Column(Modifier.weight(1f)) {
                    Text(stringResource(title), color = MaterialTheme.colorScheme.secondary)
                    if (bucket == null) {
                        Text(stringResource(R.string.labs_touch_fields, results.fields(arm)),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Text(trialText(results.metrics(arm, bucket)), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun trialText(m: TouchMetrics): String {
    if (m.taps == 0L) return "0 taps"
    val reverts = if (m.corrections == 0L) "—" else
        String.format(Locale.US, "%.1f%%", m.reverts * 100.0 / m.corrections)
    return String.format(
        Locale.US, "%d taps · dy %+.1f px\n%d deletes · %.1f/1k\n%d/%d reverted · %s",
        m.taps, m.sumDy.toDouble() / m.taps, m.deletes, m.deletes * 1000.0 / m.taps,
        m.reverts, m.corrections, reverts
    )
}

@Composable
private fun TouchBucketPreference(name: String, bucket: TouchOffsetBucket) {
    Preference(
        name = name,
        onClick = {},
        description = touchBucketText(bucket)
    )
}

@Composable
private fun AutoCorrectGroup(
    @StringRes title: Int,
    total: Int,
    match: Int,
    differ: Int,
    noOpinion: Int,
) {
    Column {
        PreferenceCategory(stringResource(title))
        HitPreference(R.string.labs_autocorrect_model_match, match, total)
        HitPreference(R.string.labs_autocorrect_model_differ, differ, total)
        HitPreference(R.string.labs_autocorrect_model_no_opinion, noOpinion, total)
    }
}

private fun touchBucketText(bucket: TouchOffsetBucket): String {
    if (bucket.count == 0L) return "n = 0"
    return String.format(
        Locale.US,
        "n = %d \u00b7 dx %.1f \u00b1 %.1f px \u00b7 dy %.1f \u00b1 %.1f px",
        bucket.count,
        bucket.meanDx,
        bucket.stdDx,
        bucket.meanDy,
        bucket.stdDy
    )
}

@Composable
private fun CounterPreference(@StringRes title: Int, value: Int) {
    Preference(name = stringResource(title), onClick = {}) {
        Text(text = value.toString())
    }
}

@Composable
private fun HitPreference(@StringRes title: Int, hits: Int, words: Int) {
    Preference(name = stringResource(title), onClick = {}) {
        Text(text = hitText(hits, words))
    }
}

private fun hitText(hits: Int, words: Int): String {
    if (words == 0) return "$hits / $words (\u2014)"
    val percent = String.format(Locale.US, "%.1f%%", hits * 100.0 / words)
    return "$hits / $words ($percent)"
}

package com.ignacioli.finecoach.features.body
import com.ignacioli.finecoach.core.presentation.AppLocale

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.ignacioli.finecoach.features.normalizeDecimalInput
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.domain.body.BodyMetricDefinition
import com.ignacioli.finecoach.core.domain.body.BodyMetricKind
import com.ignacioli.finecoach.core.domain.body.BodyMetricUnitRuleKind
import com.ignacioli.finecoach.designsystem.*
import com.ignacioli.finecoach.features.trends.FcTrendChart
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun BodyDataScreen(state: BodyDataState, onBack: () -> Unit) {
    val locale = AppLocale.currentLocale()
    var custom by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val selected = state.selected
    var inspecting by remember(state.history, state.displayUnit, selected) { mutableStateOf(false) }
    val samples = remember(state.history, state.displayUnit, selected, locale) { state.chartSamples(locale) }
    FcPlatformShell(onBack) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).testTag("body-list"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
            FcPageHeader(if (selected == null) stringResource(R.string.body_data_title) else bodyMetricDisplayName(selected, locale), onBack = { if (selected == null) onBack() else state.close() }, tag = "body")
            if (state.error) FcText(stringResource(R.string.body_error_generic), Modifier.testTag("body-error"), style = FcTypography.caption, color = FcColors.statusDestructive)
            if (selected == null) {
                FcText(state.studentName, Modifier.testTag("body-student"), style = FcTypography.headline, color = FcColors.textSecondary)
                val basic = listOf(BuiltInBodyMetric.weight, BuiltInBodyMetric.bodyFatPercent, BuiltInBodyMetric.height)
                val girths = listOf(BuiltInBodyMetric.chest, BuiltInBodyMetric.waist, BuiltInBodyMetric.hip, BuiltInBodyMetric.upperArm, BuiltInBodyMetric.thigh)
                val groups = listOf(
                    stringResource(R.string.body_group_basic) to basic.mapNotNull { metric -> state.rows.find { it.metric.id == metric.id } },
                    stringResource(R.string.body_group_measurements) to girths.mapNotNull { metric -> state.rows.find { it.metric.id == metric.id } },
                    stringResource(R.string.body_group_custom) to state.rows.filter { it.metric.kind == BodyMetricKind.custom })
                groups.forEach { (title, rows) ->
                    Column(Modifier.fillMaxWidth()) {
                        FcText(title, Modifier.padding(top = FcSpacing.space2, bottom = FcSpacing.space1),
                            style = FcTypography.sectionLabel, color = FcColors.textSecondary)
                        rows.forEach { row ->
                            BodyMetricValueRow(row, locale) { scope.launch { state.open(row.metric.id) } }
                            FcListRowDivider()
                        }
                    }
                }
            } else {
                if (selected.kind == BodyMetricKind.builtIn && selected.unitRuleKind != BodyMetricUnitRuleKind.percent) {
                    val choices = if (selected.unitRuleKind == BodyMetricUnitRuleKind.weight) listOf("kg", "lb") else listOf("cm", "in")
                    Row(Modifier.fillMaxWidth().testTag("body-units"), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                        choices.forEach { choice ->
                            FcFilterChip(choice, state.displayUnit == choice, Modifier.testTag("body-unit-$choice")) { scope.launch { state.showUnit(choice) } }
                        }
                    }
                }
                val entryUnit = state.displayUnit ?: selected.currentUnit
                FcTextField(if (selected.kind == BodyMetricKind.custom || selected.unitRuleKind == BodyMetricUnitRuleKind.percent) stringResource(R.string.body_field_value) else entryUnit,
                    state.draft, { state.draft = normalizeDecimalInput(it) }, Modifier.testTag("body-value"), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                FcButton(stringResource(R.string.common_save), Modifier.testTag("body-save"), state.draft.isNotBlank() && !state.busy) { scope.launch { state.save() } }
                if (state.history.size >= 2) {
                    FcText(state.measurementLabel(state.history.first()), Modifier.testTag("body-chart-label").then(if (inspecting) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier), style = FcTypography.caption, color = FcColors.textSecondary)
                    FcTrendChart(state.chartValues(), state.density() == com.ignacioli.finecoach.core.domain.progress.Comparison.TrendSampleDensity.sparse,
                    Modifier.fillMaxWidth().height(FcSpacing.space8 * 4 + FcSpacing.space3).testTag("body-chart"), samples = samples) { inspecting = it }
                }
                else if (state.history.size == 1) FcText(stringResource(R.string.body_chart_single_hint), Modifier.testTag("body-single"), style = FcTypography.caption, color = FcColors.textSecondary)
                else FcText(stringResource(R.string.body_chart_empty_hint), Modifier.testTag("body-empty"), style = FcTypography.caption, color = FcColors.textSecondary)
                Column(Modifier.fillMaxWidth().testTag("body-history")) {
                    state.history.forEach { measurement ->
                        BodyMetricHistoryRow(
                            dateText = measurement.localCalendarDay.toString(),
                            valueText = state.measurementLabel(measurement),
                            dateTag = "body-day-${measurement.id}",
                            valueTag = "body-history-value-${measurement.id}",
                        ) {
                            FcButton(stringResource(R.string.common_delete), Modifier.weight(1f).testTag("body-delete-${measurement.id}")) { state.pendingDelete = measurement.id }
                        }
                    }
                }
            }
        }
        if (selected == null) Row(Modifier.fillMaxWidth().padding(vertical = FcSpacing.space2).testTag("body-footer"),
            verticalAlignment = Alignment.CenterVertically) {
            FcText(stringResource(R.string.body_unit_summary, state.weightUnit, state.lengthUnit), Modifier.weight(1f).testTag("body-unit-summary"), style = FcTypography.style("callout", 400), color = FcColors.textSecondary)
            Spacer(Modifier.width(FcSpacing.space2))
            FcLinkButton(stringResource(R.string.body_add_custom_metric), Modifier.testTag("body-custom"), contentAlignment = Alignment.CenterEnd) { custom = true }
        }
    }
    if (custom) FcBottomSheet(stringResource(R.string.body_custom_sheet_title), { custom = false }, skipPartiallyExpanded = true) {
        Column(Modifier.fillMaxWidth().testTag("body-custom-sheet"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
            FcTextField(stringResource(R.string.body_custom_name), name, { name = it }, Modifier.testTag("body-custom-name"))
            FcTextField(stringResource(R.string.body_custom_unit), unit, { unit = it }, Modifier.testTag("body-custom-unit"))
            FcButton(stringResource(R.string.common_save), Modifier.testTag("body-custom-save"), name.isNotBlank() && unit.isNotBlank()) {
                scope.launch { state.createCustom(name.trim(), unit.trim()); custom = false }
            }
        }
    }
    state.pendingDelete?.let {
        FcConfirmationDialog(stringResource(R.string.body_delete_title), stringResource(R.string.body_delete_message), stringResource(R.string.common_delete),
            { scope.launch { state.confirmDelete() } }, { state.pendingDelete = null }, cancelTitle = stringResource(R.string.common_cancel), tag = "body-delete")
    }
}

private fun bodyMetricDisplayName(metric: BodyMetricDefinition, locale: Locale): String =
    BuiltInBodyMetric.fromID(metric.id)?.displayName(locale) ?: metric.name.value

/** Feature-owned value columns from the approved body-data anatomy. */
@Composable
private fun BodyMetricValueRow(row: BodyRow, locale: Locale, onClick: () -> Unit) =
    BodyMetricValueRow(bodyMetricDisplayName(row.metric, locale), row.value, row.unit, row.metric.id.toString(), onClick = onClick)

@Composable
fun BodyMetricValueRow(
    name: String,
    value: String,
    unit: String,
    idSuffix: String,
    tagPrefix: String = "body",
    onClick: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = FcComponentMetrics.row)
        .clickable(onClick = onClick).testTag("$tagPrefix-open-$idSuffix")
        .padding(vertical = FcSpacing.space3)) {
        FcText(name, Modifier.weight(1f).alignByBaseline(),
            style = FcTypography.style("callout", 400), color = FcColors.textSecondary)
        FcText(value, Modifier.width(FcSpacing.space8 * 2 + FcSpacing.space6 + FcSpacing.space1 / 2).alignByBaseline().testTag("$tagPrefix-number-$idSuffix"),
            style = FcTypography.numeralLarge, color = FcColors.textPrimary)
        FcText(unit, Modifier.width(FcSpacing.space8 * 2 + FcSpacing.space4 + FcSpacing.space1).alignByBaseline().testTag("$tagPrefix-row-unit-$idSuffix"),
            style = FcTypography.caption, color = FcColors.textSecondary)
    }
}

@Composable
fun BodyMetricHistoryRow(
    dateText: String,
    valueText: String,
    dateTag: String,
    valueTag: String,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FcText(dateText, Modifier.weight(1f).testTag(dateTag), style = FcTypography.body, color = FcColors.textPrimary)
        FcText(valueText, Modifier.testTag(valueTag), style = FcTypography.callout)
        trailing()
    }
}

package com.ignacioli.finecoach.features.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.ignacioli.finecoach.core.archive.ArchiveDisplayConverter
import com.ignacioli.finecoach.core.archive.ArchiveReadContent
import com.ignacioli.finecoach.core.archive.ArchivedBodyMetric
import com.ignacioli.finecoach.core.archive.ArchivedBodyMetricKind
import com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPageSecondary
import com.ignacioli.finecoach.designsystem.FcSectionLabel
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcText
import com.ignacioli.finecoach.designsystem.FcTypography
import com.ignacioli.finecoach.features.body.BodyMetricHistoryRow
import com.ignacioli.finecoach.features.body.BodyMetricValueRow

/** M2-14 身体数据 (read-only): reuses BodyMetricValueRow with student name and "+ 自定义指标" omitted. */
@Composable
fun ViewerBodyDataScreen(
    content: ArchiveReadContent,
    converter: ArchiveDisplayConverter,
    onOpenMetric: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = remember(content) { runCatching { content.bodyMetrics() }.getOrDefault(emptyList()) }
    fun builtIns(order: List<BuiltInBodyMetric>): List<ArchivedBodyMetric> = order.mapNotNull { target ->
        metrics.firstOrNull { (it.kind as? ArchivedBodyMetricKind.BuiltIn)?.metric == target }
    }
    val sections = listOf(
        "基本指标" to builtIns(listOf(BuiltInBodyMetric.weight, BuiltInBodyMetric.bodyFatPercent, BuiltInBodyMetric.height)),
        "围度" to builtIns(listOf(BuiltInBodyMetric.chest, BuiltInBodyMetric.waist, BuiltInBodyMetric.hip, BuiltInBodyMetric.upperArm, BuiltInBodyMetric.thigh)),
        "自定义指标" to metrics.filter { it.kind == ArchivedBodyMetricKind.Custom },
    )
    FcPageSecondary(
        title = "身体数据",
        onBack = onBack,
        modifier = modifier.testTag("viewer-body-root"),
        tag = "viewer-body",
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = FcSpacing.space6)
                .testTag("viewer-body-content"),
        ) {
            sections.forEach { (title, items) ->
                if (items.isNotEmpty()) {
                    FcSectionLabel(title, Modifier.padding(top = FcSpacing.space6, bottom = FcSpacing.space1))
                    FcListRowDivider()
                    items.forEach { metric ->
                        val (value, unit) = ArchiveViewerPresentation.latestMetricDisplay(metric, content, converter)
                        BodyMetricValueRow(
                            name = ArchiveViewerPresentation.metricName(metric),
                            value = value,
                            unit = unit,
                            idSuffix = metric.key,
                            tagPrefix = "viewer-body",
                            onClick = { onOpenMetric(metric.key) },
                        )
                        FcListRowDivider()
                    }
                }
            }
            FcText(
                "单位 · ${converter.settings.weightUnit} / ${converter.settings.lengthUnit}（可在设置中切换）",
                Modifier.padding(top = FcSpacing.space6).testTag("viewer-body-unit-summary"),
                style = FcTypography.style("callout", 400),
                color = FcColors.textSecondary,
            )
        }
    }
}

/** M2-14 subpage: measurements for one metric, newest first, read-only (no delete button). */
@Composable
fun ViewerMetricHistoryScreen(
    content: ArchiveReadContent,
    metricKey: String,
    converter: ArchiveDisplayConverter,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metric = remember(content, metricKey) { content.snapshot.bodyMetrics.firstOrNull { it.key == metricKey } }
    val measurements = remember(content, metricKey) {
        runCatching { content.measurements(metricKey) }.getOrDefault(emptyList()).reversed()
    }
    FcPageSecondary(
        title = metric?.let(ArchiveViewerPresentation::metricName) ?: "身体数据",
        onBack = onBack,
        modifier = modifier.testTag("viewer-metric-root"),
        tag = "viewer-metric",
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = FcSpacing.space4, bottom = FcSpacing.space6)
                .testTag("viewer-metric-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        ) {
            FcSectionLabel("历史记录")
            Column(Modifier.fillMaxWidth().testTag("viewer-metric-history")) {
                measurements.forEachIndexed { index, measurement ->
                    val display = metric?.let { ArchiveViewerPresentation.metricDisplay(measurement, it, converter) }
                    val valueText = display?.let { (v, u) -> if (u.isEmpty()) v else "$v $u" }.orEmpty()
                    BodyMetricHistoryRow(
                        dateText = measurement.localDay.toString(),
                        valueText = valueText,
                        dateTag = "viewer-metric-day-$index",
                        valueTag = "viewer-metric-value-$index",
                    )
                }
            }
        }
    }
}

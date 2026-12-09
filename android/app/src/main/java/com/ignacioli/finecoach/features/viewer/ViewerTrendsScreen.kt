package com.ignacioli.finecoach.features.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.archive.ArchiveDisplayConverter
import com.ignacioli.finecoach.core.archive.ArchiveReadContent
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.designsystem.FcPageSecondary
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.rememberExerciseCatalogMetadata
import com.ignacioli.finecoach.features.trends.TrendExercisePickerSheet
import com.ignacioli.finecoach.features.trends.TrendMetric
import com.ignacioli.finecoach.features.trends.TrendsBodyContent
import java.time.ZoneId

/**
 * M2-15 trends & personal best (read-only): reuses S3 TrendsBodyContent, TrendExercisePickerSheet,
 * FcTrendChart, and PersonalBestRow over archive-only sessions.
 */
@Composable
fun ViewerTrendsScreen(
    content: ArchiveReadContent,
    converter: ArchiveDisplayConverter,
    zone: ZoneId,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = AppLocale.currentLocale()
    val catalogMetadata = rememberExerciseCatalogMetadata()
    val entries = remember(content) { runCatching { content.trendExercises() }.getOrDefault(emptyList()) }
    var selectedKey by remember(content) { mutableStateOf(entries.firstOrNull()?.key) }
    var metric by remember { mutableStateOf(TrendMetric.weight) }
    var pickerOpen by remember { mutableStateOf(false) }

    val page = remember(content, converter, selectedKey, metric, zone, locale, catalogMetadata) {
        ArchiveViewerPresentation.trendsContent(
            content = content,
            converter = converter,
            selectedKey = selectedKey,
            metric = metric,
            zone = zone,
            locale = locale,
            context = context,
            catalogMetadata = catalogMetadata,
        )
    }

    FcPageSecondary(
        title = stringResource(R.string.archive_module_trends),
        onBack = onBack,
        modifier = modifier.testTag("viewer-trends-root"),
        tag = "viewer-trends",
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = FcSpacing.space4, bottom = FcSpacing.space6)
                .testTag("viewer-trends-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        ) {
            TrendsBodyContent(
                page = page,
                onOpenPicker = { pickerOpen = true },
                onSelectMetric = { idx -> page.metrics.getOrNull(idx)?.let { metric = it } },
                tagPrefix = "viewer-trends",
                showConformanceDividers = false,
            )
        }
    }

    if (pickerOpen) {
        TrendExercisePickerSheet(
            options = page.options,
            selectedID = page.selected?.id,
            onSelect = { option ->
                val matched = entries.firstOrNull { ArchiveReadContent.exerciseId(it.key) == option.id }
                selectedKey = matched?.key
                pickerOpen = false
            },
            onDismiss = { pickerOpen = false },
            tagPrefix = "viewer-trends",
        )
    }
}

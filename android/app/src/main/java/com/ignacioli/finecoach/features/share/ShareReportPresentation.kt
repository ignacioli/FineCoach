package com.ignacioli.finecoach.features.share

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import com.ignacioli.finecoach.core.reporting.*
import com.ignacioli.finecoach.designsystem.TrainedBodyPartsSummary
import java.math.BigDecimal
import java.time.ZoneId
import java.util.Locale

internal fun reportDay(dto: ShareReportDTO, zone: ZoneId, locale: Locale = Locale.getDefault()) =
    dto.sessionDateUTC?.atZone(zone)?.toLocalDate()?.let { LocaleDateFormatting.monthDayFullWeekday(it, locale) }.orEmpty()

@Composable
internal fun reportTitle(dto: ShareReportDTO): String =
    dto.trainingFocus?.takeIf { it.isNotEmpty() }?.let {
        stringResource(R.string.history_report_focus_title, it)
    } ?: stringResource(R.string.history_report_default_title)

internal fun reportParts(dto: ShareReportDTO): TrainedBodyPartsSummary {
    val primary = dto.exercises.mapNotNull { it.primaryBodyPart }.toSet()
    return TrainedBodyPartsSummary(primary, dto.exercises.flatMap { it.secondaryBodyParts }.toSet() - primary)
}

internal fun reportStatItems(dto: ShareReportDTO): List<Pair<String, Int>> = buildList {
    if (dto.exercises.isNotEmpty()) {
        add(dto.exercises.sumOf { it.confirmedSets.size }.toString() to R.string.history_stat_total_sets)
        add(dto.exercises.flatMap { it.confirmedSets }.mapNotNull { it.repetitionCount?.toBigDecimalOrNull() }.fold(BigDecimal.ZERO, BigDecimal::add).stripTrailingZeros().toPlainString() to R.string.history_stat_total_reps)
    }
    if (dto.trainingVolume != null) add(dto.trainingVolume to R.string.share_stat_volume_kg)
    else dto.durationSeconds?.toBigDecimalOrNull()?.let { add(it.divideToIntegralValue(BigDecimal(60)).toPlainString() to R.string.history_stat_minutes) }
}

@Composable
internal fun reportStats(dto: ShareReportDTO): List<Pair<String, String>> =
    reportStatItems(dto).map { (value, @StringRes labelRes) -> value to stringResource(labelRes) }

/** Whole content blocks only; the footer stays last. An indivisible oversized block fails explicitly. */
internal fun splitReportBlocks(heights: List<Int>, maxHeight: Int = 8000, pagePadding: Int = 0,
    spacingBefore: List<Int> = List(heights.size) { 0 }): List<List<Int>> {
    require(maxHeight > 0 && pagePadding >= 0 && spacingBefore.size == heights.size && spacingBefore.all { it >= 0 } &&
        heights.all { it > 0 && it + pagePadding <= maxHeight }) { "Report block exceeds image limit" }
    val pages = mutableListOf<MutableList<Int>>()
    var used = pagePadding
    heights.forEachIndexed { index, height ->
        val gap = if (pages.lastOrNull()?.isNotEmpty() == true) spacingBefore[index] else 0
        if (pages.isEmpty() || used + gap + height > maxHeight) { pages += mutableListOf<Int>(); used = pagePadding }
        else used += gap
        pages.last() += index; used += height
    }
    return pages
}

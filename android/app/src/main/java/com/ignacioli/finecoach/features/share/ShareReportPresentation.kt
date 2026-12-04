package com.ignacioli.finecoach.features.share

import com.ignacioli.finecoach.core.reporting.*
import com.ignacioli.finecoach.designsystem.TrainedBodyPartsSummary
import java.math.BigDecimal
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun reportDay(dto: ShareReportDTO, zone: ZoneId) = dto.sessionDateUTC?.atZone(zone)
    ?.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.SIMPLIFIED_CHINESE))?.replace("星期", "周").orEmpty()
internal fun reportTitle(dto: ShareReportDTO) = dto.trainingFocus?.takeIf { it.isNotEmpty() }?.let { "${it}训练" } ?: "训练报告"
internal fun reportParts(dto: ShareReportDTO): TrainedBodyPartsSummary {
    val primary = dto.exercises.mapNotNull { it.primaryBodyPart }.toSet()
    return TrainedBodyPartsSummary(primary, dto.exercises.flatMap { it.secondaryBodyParts }.toSet() - primary)
}
internal fun reportStats(dto: ShareReportDTO): List<Pair<String,String>> = buildList {
    if (dto.exercises.isNotEmpty()) {
        add(dto.exercises.sumOf { it.confirmedSets.size }.toString() to "总组数")
        add(dto.exercises.flatMap { it.confirmedSets }.mapNotNull { it.repetitionCount?.toBigDecimalOrNull() }.fold(BigDecimal.ZERO, BigDecimal::add).stripTrailingZeros().toPlainString() to "总次数")
    }
    if (dto.trainingVolume != null) add(dto.trainingVolume to "总容量 kg")
    else dto.durationSeconds?.toBigDecimalOrNull()?.let { add(it.divideToIntegralValue(BigDecimal(60)).toPlainString() to "分钟") }
}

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

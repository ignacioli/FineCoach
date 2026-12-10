package com.ignacioli.finecoach.features.share
import com.ignacioli.finecoach.core.presentation.AppLocale

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.reporting.*
import com.ignacioli.finecoach.designsystem.*
import java.time.ZoneId
import java.util.Locale

/** Feature-owned DS-BASE composition. The same blocks render preview and exported PNGs. */
internal fun reportBlockKeys(dto: ShareReportDTO) = buildList {
    add("header")
    if (reportStatItems(dto).isNotEmpty()) add("stats")
    if (!reportParts(dto).isEmpty) add("parts")
    dto.exercises.indices.forEach { add("exercise-$it") }
    if (dto.personalBests.isNotEmpty()) add("bests")
    if (dto.gainRows.isNotEmpty() || dto.milestoneSessionNumber != null || dto.attendanceStreakWeeks != null) add("gains")
    if (!dto.studentFacingSummary.isNullOrEmpty()) add("summary")
    add("footer")
}

@Composable
fun ShareReportCard(dto: ShareReportDTO, zone: ZoneId, modifier: Modifier = Modifier, blocks: List<String> = reportBlockKeys(dto)) {
    val locale = AppLocale.currentLocale()
    Column(modifier.fillMaxWidth().background(FcColors.surfacePage).testTag("share-card")) {
        blocks.forEachIndexed { index, key ->
            Column(Modifier.fillMaxWidth().testTag("share-block-$key")) {
                if (index > 0) Spacer(Modifier.height(if (key.startsWith("exercise-") && key != "exercise-0") FcSpacing.space4 else FcSpacing.space6))
                when {
                    key == "header" -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
                        if (dto.sessionDateUTC != null) FcText(reportDay(dto, zone, locale), Modifier.testTag("share-date"), style = FcTypography.style("callout",400), color = FcColors.textSecondary)
                        FcText(reportTitle(dto), Modifier.testTag("share-title"), style = FcTypography.titleLarge, color = FcColors.textPrimary)
                        dto.studentDisplayName?.let { FcText(it, Modifier.testTag("share-name"), style = FcTypography.style("callout",400), color = FcColors.textSecondary) }
                    }
                    key == "stats" -> Row(Modifier.fillMaxWidth()) { reportStats(dto).forEachIndexed { i,(value,label) ->
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
                            FcText(value, Modifier.testTag("share-stat-$i-value"), style = FcTypography.numeralLarge, color = FcColors.textPrimary)
                            FcText(label, Modifier.testTag("share-stat-$i-label"), style = FcTypography.caption, color = FcColors.textSecondary)
                        }
                    } }
                    key == "parts" -> ReportSection(stringResource(R.string.history_section_body_parts), "share-parts") { FcBodyDiagram(reportParts(dto), tag = "share-body") }
                    key.startsWith("exercise-") -> {
                        val n = key.removePrefix("exercise-").toInt()
                        if (n == 0) ReportSection(stringResource(R.string.history_section_exercises), "share-exercises") { ReportExercise(dto.exercises[n], n) }
                        else ReportExercise(dto.exercises[n],n)
                    }
                    key == "bests" -> ReportSection(stringResource(R.string.trends_personal_bests), "share-bests") { dto.personalBests.forEachIndexed { i, best ->
                        FcListRow(best.displayName, Modifier.testTag("share-best-$i"), subtitle = best.summary)
                    } }
                    key == "gains" -> ReportSection(stringResource(R.string.session_gains_title), "share-gains") {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
                            dto.gainRows.forEachIndexed { i, row ->
                                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
                                    FlowGainTitle(row, i)
                                    FcText(stringResource(R.string.session_gains_progress_line, row.previous, row.current), Modifier.testTag("share-gain-$i-detail"), style = FcTypography.caption, color = FcColors.textSecondary)
                                }
                            }
                            dto.milestoneSessionNumber?.let { ReportMilestone(stringResource(R.string.session_gains_milestone_title, it), stringResource(R.string.session_gains_milestone_subtitle), "milestone") }
                            dto.attendanceStreakWeeks?.let { ReportMilestone(pluralStringResource(R.plurals.session_gains_streak_title, it, it), stringResource(R.string.session_gains_streak_subtitle), "streak") }
                        }
                    }
                    key == "summary" -> ReportSection(stringResource(R.string.share_section_summary), "share-summary") { FcText(dto.studentFacingSummary.orEmpty(), style = FcTypography.body, color = FcColors.textPrimary) }
                    key == "footer" -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space3)) {
                        FcListRowDivider(Modifier.testTag("conformance:Divider"))
                        FcText(stringResource(R.string.share_footer_privacy), Modifier.testTag("share-footer"), style = FcTypography.caption, color = FcColors.textSecondary)
                    }
                }
            }
        }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowGainTitle(row: ShareReportGainDTO, i: Int) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2), itemVerticalAlignment = Alignment.CenterVertically) {
        FcText(row.displayName, Modifier.testTag("share-gain-$i-name"), style = FcTypography.headline, color = FcColors.textPrimary)
        if (row.isNewRecord) Box(Modifier.testTag("share-gain-$i-badge")) { FcSetRowRecordBadge(visualTagPrefix = "conformance:DS-SET-ROW · new-record") }
    }
}
@Composable
private fun ReportMilestone(title: String, subtitle: String, tag: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpacing.space3)) {
        Image(painterResource(R.drawable.mascot_heart_sticker),null,Modifier.size(FcSpacing.space8 + FcSpacing.space2).testTag(if (tag == "streak") "share-streak-sticker" else "conformance:mascot-heart-sticker"))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
            FcText(title, Modifier.testTag("share-$tag-title"), style = FcTypography.headline, color = FcColors.textPrimary)
            FcText(subtitle, Modifier.testTag("share-$tag-subtitle"), style = FcTypography.caption, color = FcColors.textSecondary)
        }
    }
}
@Composable
private fun ReportSection(title: String, tag: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space3)) {
        FcListRowDivider(Modifier.testTag("conformance:Divider"))
        FcSectionLabel(title, Modifier.testTag("$tag-label"))
        content()
    }
}
@Composable
private fun ReportExercise(exercise: ShareReportExerciseDTO, index: Int) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpacing.space3)) {
            FcEquipmentIcon.icon(exercise.equipmentIcon, ShareReportPolicy.names(setOfNotNull(exercise.primaryBodyPart), Locale.SIMPLIFIED_CHINESE))?.let {
                Box(Modifier.size(FcComponentMetrics.icon).background(FcColors.surfacePage).testTag("conformance:base-background")) { FcEquipmentIconView(it, Modifier.testTag("conformance:icon / ${it.name.replace('_','-')}")) }
            }
            FcText(exercise.displayName, Modifier.testTag("share-exercise-$index-name"), style = FcTypography.headline, color = FcColors.textPrimary)
        }
        exercise.confirmedSets.chunked(3).forEachIndexed { row, sets ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
                sets.forEach { set -> Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
                    FcText((set.orderIndex+1).toString(), Modifier.testTag("share-exercise-$index-set-${set.orderIndex}-ordinal"), style = FcTypography.caption, color = FcColors.textDisabled)
                    FcText(set.summary, Modifier.testTag("share-exercise-$index-set-${set.orderIndex}-value"), style = FcTypography.compact, color = FcColors.textPrimary)
                } }
                repeat(3-sets.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

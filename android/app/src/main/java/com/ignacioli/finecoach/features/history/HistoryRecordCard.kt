package com.ignacioli.finecoach.features.history

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.core.presentation.ExerciseDisplayNameResolver
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import com.ignacioli.finecoach.designsystem.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

internal fun historyDay(instant: Instant, zone: ZoneId, locale: Locale = Locale.getDefault()): String =
    LocaleDateFormatting.monthDayWithWeekday(instant, zone, locale, bullet = false)

internal fun historyMinutes(seconds: String): String =
    BigDecimal(seconds).divide(BigDecimal(60), 0, RoundingMode.HALF_UP).max(BigDecimal.ONE).toPlainString()

internal fun historyDuration(context: Context, seconds: String): String =
    context.getString(R.string.common_duration_minutes, historyMinutes(seconds).toInt())

@Composable
internal fun historyDuration(seconds: String): String =
    stringResource(R.string.common_duration_minutes, historyMinutes(seconds).toInt())

internal fun historyFocus(focus: Set<BodyPart>, locale: Locale = Locale.getDefault(), separator: String = ", "): String =
    BodyPart.entries.filter { it in focus }.joinToString(separator) { it.displayName(locale) }

@Composable
internal fun historyFocus(focus: Set<BodyPart>, locale: Locale = Locale.getDefault()): String =
    historyFocus(focus, locale, stringResource(R.string.common_list_separator))

@Composable
internal fun HistoryCaption(text: String, modifier: Modifier = Modifier) {
    FcText(text, modifier, style = FcTypography.caption, color = FcColors.textSecondary)
}

@Composable
internal fun HistoryEmpty(title: String, body: String, tag: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = FcSpacing.space4).testTag(tag),
        verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
        FcText(title, style = FcTypography.headline, color = FcColors.textPrimary)
        HistoryCaption(body)
    }
}

data class SessionRecordDisplaySet(
    val id: String,
    val summary: String,
)

data class SessionRecordDisplayExercise(
    val id: String,
    val name: String,
    val sourceID: StableExerciseID? = null,
    val showEquipmentSlot: Boolean = false,
    val equipmentIcon: FcEquipmentIcon? = null,
    val sets: List<SessionRecordDisplaySet>,
)

data class SessionRecordDisplayModel(
    val dateText: String?,
    val titleText: String,
    val studentName: String = "",
    val stats: List<Pair<String, String>>,
    val bodyParts: TrainedBodyPartsSummary? = null,
    val exercises: List<SessionRecordDisplayExercise>,
    val summaryText: String? = null,
)

/** Page-only allowlist: completed sets, focus, date, statistics and nonempty student summary. */
@Composable
internal fun HistoryRecordCard(detail: HistoryDetail, zone: ZoneId, studentName: String = "",
    gains: com.ignacioli.finecoach.core.domain.progress.SessionGains = com.ignacioli.finecoach.core.domain.progress.SessionGains(),
    preferences: Map<StableExerciseID, ExercisePreferenceRecord> = emptyMap()) {
    val locale = AppLocale.currentLocale()
    val metadata = rememberExerciseCatalogMetadata()
    val session = detail.content.session
    val exercises = detail.content.exercises.sortedBy { it.orderIndex }
    val sets = exercises.flatMap { it.sets }.filter { it.state == SetRecordingState.completed }
    val reps = sets.mapNotNull { it.repetitionCount }.fold(BigDecimal.ZERO, BigDecimal::add)
    val stats = buildList {
        if (exercises.isNotEmpty()) {
            add(detail.statistics.completedSetCount.toString() to stringResource(R.string.history_stat_total_sets))
            if (reps > BigDecimal.ZERO) add(historyGrouped(reps, locale) to stringResource(R.string.history_stat_total_reps))
        }
        // The page's default iOS report shows duration; volume disclosure is a later slice.
        if (BigDecimal(detail.statistics.displayedDurationSeconds.canonicalString) > BigDecimal.ZERO)
            add(historyMinutes(detail.statistics.displayedDurationSeconds.canonicalString) to stringResource(R.string.history_stat_minutes))
    }
    val focusText = historyFocus(session.trainingFocus, locale)
    val model = SessionRecordDisplayModel(
        dateText = session.completedAtUTC?.let { historyDay(it, zone, locale) },
        titleText = if (focusText.isEmpty()) stringResource(R.string.history_report_default_title) else stringResource(R.string.history_report_focus_title, focusText),
        studentName = studentName,
        stats = stats,
        bodyParts = null,
        exercises = exercises.map { exercise ->
            SessionRecordDisplayExercise(
                id = exercise.sessionExerciseID.value,
                name = ExerciseDisplayNameResolver.resolve(
                    exercise.sourceKind, exercise.sourceID, exercise.displayNameSnapshot,
                    metadata, preferences, locale,
                ),
                sourceID = exercise.sourceID.takeUnless { exercise.sourceKind == ExerciseSourceKind.sessionOnly },
                showEquipmentSlot = true,
                equipmentIcon = null,
                sets = exercise.sets.filter { it.state == SetRecordingState.completed }.sortedBy { it.orderIndex }.map { set ->
                    SessionRecordDisplaySet(set.trainingSetID.value, set.toDomain().displaySummary(locale = locale))
                },
            )
        },
        summaryText = session.studentFacingSummary?.takeIf { it.isNotEmpty() },
    )
    ReadOnlySessionRecordCard(model, tagPrefix = "history", useHistoryItemTags = true) {
        SessionGainsSection(gains, "history-gains", preferences)
    }
}

@Composable
fun ReadOnlySessionRecordCard(
    model: SessionRecordDisplayModel,
    modifier: Modifier = Modifier,
    tagPrefix: String = "history",
    useHistoryItemTags: Boolean = false,
    gainsContent: (@Composable () -> Unit)? = null,
) {
    val totalRepsLabel = stringResource(R.string.history_stat_total_reps)
    Column(modifier.fillMaxWidth().testTag("$tagPrefix-record-card"),
        verticalArrangement = Arrangement.spacedBy(FcSpacing.space6)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
            model.dateText?.let {
                FcText(it, Modifier.testTag("$tagPrefix-record-date"), style = FcTypography.style("callout", 400), color = FcColors.textSecondary)
            }
            FcText(model.titleText,
                Modifier.testTag("$tagPrefix-record-title"), style = FcTypography.titleLarge, color = FcColors.textPrimary)
            if (model.studentName.isNotEmpty()) FcText(model.studentName, Modifier.testTag("$tagPrefix-student-name"),
                style = FcTypography.style("callout", 400), color = FcColors.textSecondary)
        }
        if (model.stats.isNotEmpty()) Row(Modifier.fillMaxWidth().testTag("$tagPrefix-record-stats"), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
            model.stats.forEach { (value, label) -> Column(Modifier.weight(1f).testTag("$tagPrefix-stat-$label"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
                FcText(value, Modifier.then(if (label == totalRepsLabel) Modifier.testTag("$tagPrefix-total-reps") else Modifier), style = FcTypography.numeralLarge, color = FcColors.textPrimary)
                HistoryCaption(label)
            } }
        }
        model.bodyParts?.takeIf { !it.isEmpty }?.let { parts ->
            HistoryRecordSection(stringResource(R.string.history_section_body_parts), "$tagPrefix-record-parts") {
                FcBodyDiagram(parts, tag = "$tagPrefix-body")
            }
        }
        if (model.exercises.isNotEmpty()) HistoryRecordSection(stringResource(R.string.history_section_exercises), "$tagPrefix-record-exercises") {
            model.exercises.forEachIndexed { exerciseIndex, exercise ->
                if (exerciseIndex > 0) Spacer(Modifier.height(FcSpacing.space4))
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                        if (exercise.showEquipmentSlot) {
                            FcEquipmentIconForExercise(exercise.sourceID,
                                Modifier.testTag("conformance:icon / ${historyEquipmentName(exercise.sourceID)}"))
                        } else {
                            exercise.equipmentIcon?.let { icon ->
                                FcEquipmentIconView(icon)
                            }
                        }
                        FcText(exercise.name,
                            if (useHistoryItemTags) Modifier.testTag("history-snapshot-${exercise.id}") else Modifier.testTag("$tagPrefix-exercise-${exercise.id}"),
                            style = FcTypography.headline, color = FcColors.textPrimary)
                    }
                    exercise.sets.chunked(3).forEachIndexed { rowIndex, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                            row.forEachIndexed { index, set ->
                                HistorySetCell("${rowIndex * 3 + index + 1}", set.summary,
                                    Modifier.weight(1f).alignByBaseline().testTag(
                                        if (useHistoryItemTags) "history-set-${set.id}" else "$tagPrefix-set-${set.id}",
                                    ))
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        gainsContent?.invoke()
        model.summaryText?.takeIf { it.isNotEmpty() }?.let { summary ->
            HistoryRecordSection(stringResource(R.string.history_section_summary), "$tagPrefix-record-summary") {
                FcText(summary, style = FcTypography.body, color = FcColors.textPrimary)
            }
        }
    }
}

// Match iOS ShareReportCardView.swift:250 minimumScaleFactor; Android then wraps (AD-09).
private const val HistorySetMinimumScale = 0.8f

/** Publish the value baseline for the enclosing three-cell row as well as the index/value pair. */
@Composable
private fun HistorySetCell(index: String, value: String, modifier: Modifier) {
    val style = FcTypography.style("callout", 400)
    val glued = remember(value) { value.replace(Regex("(?<=\\d) (?=[^\\s\\d×])|(?<=×) (?=\\d)"), "\u00a0") }
    val autoSize = remember(style.fontSize) { object : TextAutoSize {
        override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
            for (step in 100 downTo (HistorySetMinimumScale * 100).toInt()) {
                val size = style.fontSize * (step / 100f)
                val result = performLayout(constraints, text, size)
                if (result.lineCount == 1 && !result.hasVisualOverflow) return size
            }
            return style.fontSize * HistorySetMinimumScale
        }
        override fun equals(other: Any?) = this === other
        override fun hashCode() = System.identityHashCode(this)
    } }
    Layout(modifier = modifier, content = {
        FcText(index, style = FcTypography.caption, color = FcColors.textDisabled)
        FcText(glued, style = style, color = FcColors.textPrimary, autoSize = autoSize,
            softWrap = true, maxLines = Int.MAX_VALUE, overflow = TextOverflow.Visible)
    }) { measurables, constraints ->
        val indexPlaceable = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
        val gap = FcSpacing.space1.roundToPx()
        val valuePlaceable = measurables[1].measure(constraints.copy(minWidth = 0, minHeight = 0,
            maxWidth = (constraints.maxWidth - indexPlaceable.width - gap).coerceAtLeast(0)))
        val baseline = maxOf(indexPlaceable[FirstBaseline], valuePlaceable[FirstBaseline])
        val indexY = baseline - indexPlaceable[FirstBaseline]
        val valueY = baseline - valuePlaceable[FirstBaseline]
        layout(constraints.constrainWidth(indexPlaceable.width + gap + valuePlaceable.width),
            constraints.constrainHeight(maxOf(indexY + indexPlaceable.height, valueY + valuePlaceable.height)),
            alignmentLines = mapOf(FirstBaseline to baseline)) {
            indexPlaceable.placeRelative(0, indexY)
            valuePlaceable.placeRelative(indexPlaceable.width + gap, valueY)
        }
    }
}

@Composable
private fun HistoryRecordSection(title: String, tag: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().testTag(tag), verticalArrangement = Arrangement.spacedBy(FcSpacing.space3)) {
        FcListRowDivider(Modifier.testTag("conformance:Divider"))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
            FcSectionLabel(title)
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}

private fun historyGrouped(value: BigDecimal, locale: Locale = Locale.getDefault()): String {
    val formatLocale = if (AppLocale.isSimplifiedChinese(locale)) Locale.SIMPLIFIED_CHINESE else Locale.US
    return java.text.NumberFormat.getNumberInstance(formatLocale).apply {
        maximumFractionDigits = 1
    }.format(value)
}

@Composable
private fun historyEquipmentName(id: StableExerciseID?): String {
    val metadata = rememberExerciseCatalogMetadata()
    val facet = metadata[id]
    return FcEquipmentIcon.icon(facet?.equipmentClass, facet?.primaryMuscleGroup)?.name?.replace('_', '-') ?: "unmapped"
}

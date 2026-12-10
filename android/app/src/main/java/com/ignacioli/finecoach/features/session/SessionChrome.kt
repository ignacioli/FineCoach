package com.ignacioli.finecoach.features.session
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.core.presentation.ExerciseDisplayNameResolver

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.*
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.training.*
import com.ignacioli.finecoach.designsystem.*
import kotlinx.coroutines.delay
import java.time.Duration
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SessionHeader(student: String, content: SessionContentRecord?, clock: AppClock, back: () -> Unit) {
    val locale = AppLocale.currentLocale()
    val listSeparator = stringResource(R.string.common_list_separator)
    val backDescription = stringResource(R.string.common_back)
    // S1-D40/D42: on token line boxes the title → meta gap is space.4 (P0-a2).
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
        Box(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(FcSpacing.space4).alignByBaseline()) {
                    FcSymbol(FcGlyph.PageBack, visualTag = "active-session-back-glyph")
                }
                FcText(stringResource(R.string.session_title_in_progress), Modifier.alignByBaseline().semantics { heading() }, style = FcTypography.style("titleEmphasis", 700), color = FcColors.textPrimary)
            }
            // DS-PAGE-HEADER: the 44dp hit area overlays the 16dp leading slot.
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.TopStart) {
                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                    .offset(x = -(FcComponentMetrics.touch - FcSpacing.space4) / 2).requiredSize(FcComponentMetrics.touch)
                    .testTag("active-session-back").semantics { contentDescription = backDescription }
                    .clickable(onClick = back)) { }
            }
        }
        Row(Modifier.fillMaxWidth().padding(end = FcSpacing.space6 + FcSpacing.space1).testTag("session-meta"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
            val focus = content?.session?.trainingFocus.orEmpty().sortedBy { it.ordinal }.joinToString(listSeparator) { it.displayName(locale) }
            Box(Modifier.weight(1f)) {
                FcText(student + if (focus.isNotEmpty()) " · $focus" else "", Modifier.testTag("session-student"), style = FcTypography.headline, color = FcColors.textSecondary)
            }
            content?.let {
                var seconds by remember(it.session.startedAtUTC) { mutableLongStateOf(0) }
                LaunchedEffect(it.session.startedAtUTC) {
                    while (true) { seconds = Duration.between(it.session.startedAtUTC, clock.now()).seconds.coerceAtLeast(0); delay(1000) }
                }
                val elapsed = if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
                    else "%02d:%02d".format(seconds / 60, seconds % 60)
                FcText(elapsed, Modifier.testTag("session-clock"), style = FcTypography.headline, color = FcColors.actionPrimary)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SessionExerciseHeader(row: SessionExerciseRecord, previous: TrainingSetRecord?, previousCount: Int, selected: Boolean, enabled: Boolean, displayName: String? = null, onSelect: () -> Unit) {
    val locale = AppLocale.currentLocale()
    val resolvedName = displayName ?: ExerciseDisplayNameResolver.resolve(
        row.sourceKind, row.sourceID, row.displayNameSnapshot, rememberExerciseCatalogMetadata(), emptyMap(), locale,
    )
    Row(Modifier.fillMaxWidth().layout { measurable, constraints ->
        val natural = measurable.minIntrinsicHeight(constraints.maxWidth)
        val measured = measurable.measure(constraints.copy(minHeight = FcComponentMetrics.touch.roundToPx()))
        // Keep the full hit region; its trailing padding does not push the visible set rows down.
        layout(measured.width, maxOf(natural, measured.height - (FcSpacing.space2 + FcComponentMetrics.hairline).roundToPx())) { measured.placeRelative(0, 0) }
    }
        .testTag("session-exercise-${row.sessionExerciseID.value}").semantics { this.selected = selected }
        .clickable(enabled = enabled, onClick = onSelect), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
        FcEquipmentIconForExercise(row.sourceID.takeUnless { row.sourceKind == ExerciseSourceKind.sessionOnly },
            Modifier.testTag("session-icon-${row.sessionExerciseID.value}"))
        val metaText = previous?.let {
            val countLabel = pluralStringResource(R.plurals.session_last_set_count, previousCount, previousCount)
            stringResource(R.string.session_last_reference_format, it.toDomain().displaySummary(locale = locale), countLabel)
        } ?: stringResource(
            when (row.recordModeSnapshot) {
                com.ignacioli.finecoach.core.domain.common.RecordMode.weightReps -> R.string.session_record_mode_weight_reps
                com.ignacioli.finecoach.core.domain.common.RecordMode.reps -> R.string.session_record_mode_reps
                com.ignacioli.finecoach.core.domain.common.RecordMode.duration -> R.string.session_record_mode_duration
                com.ignacioli.finecoach.core.domain.common.RecordMode.cardio -> R.string.session_record_mode_cardio
            },
        )
        FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space1),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            FcText(resolvedName, Modifier.padding(end = FcSpacing.space2), style = FcTypography.exerciseTitle, color = FcColors.textPrimary)
            FcText(metaText, Modifier.testTag(if (previous != null) "session-previous-${row.sessionExerciseID.value}" else "session-mode-${row.sessionExerciseID.value}"),
                style = FcTypography.caption, color = FcColors.textSecondary)
        }
    }
}

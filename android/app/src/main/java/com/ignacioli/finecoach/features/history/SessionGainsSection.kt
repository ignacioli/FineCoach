package com.ignacioli.finecoach.features.history
import com.ignacioli.finecoach.core.presentation.AppLocale

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.StableExerciseID
import com.ignacioli.finecoach.core.domain.progress.SessionGains
import com.ignacioli.finecoach.core.domain.training.*
import com.ignacioli.finecoach.core.presentation.ExerciseDisplayNameResolver
import com.ignacioli.finecoach.designsystem.*
import java.time.ZoneId
import java.util.Locale

internal suspend fun loadSessionGains(detail: HistoryDetail, progress: ProgressUseCases?, zone: ZoneId): ApplicationResult<SessionGains> {
    if (progress == null) return ApplicationResult.Success(SessionGains())
    return when (val result = progress.load(detail.content.session.studentID)) {
        is ApplicationResult.Failure -> result
        is ApplicationResult.Success -> ApplicationResult.Success(progress.gains(detail.content.toDomain().session, result.value, zone))
    }
}

/** D-b: the same feature-owned composition for summary and coach history. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionGainsSection(gains: SessionGains, tag: String, preferences: Map<StableExerciseID, ExercisePreferenceRecord> = emptyMap()) {
    if (gains.isEmpty) return
    val locale = AppLocale.currentLocale()
    val metadata = rememberExerciseCatalogMetadata()
    val newRecordLabel = stringResource(R.string.ds_set_new_record_badge)
    Column(Modifier.fillMaxWidth().testTag(tag), verticalArrangement = Arrangement.spacedBy(FcSpacing.space3)) {
        FcSectionLabel(stringResource(R.string.session_gains_title))
        Column(Modifier.fillMaxWidth()) {
            gains.rows.forEachIndexed { index, row ->
                if (index > 0) FcListRowDivider()
                // DS-LIST-ROW's approved action slot; the shared Android row has no title slot.
                Column(Modifier.fillMaxWidth().heightIn(min = FcComponentMetrics.row)
                    .semantics(mergeDescendants = true) { if (row.isNewRecord) stateDescription = newRecordLabel }
                    .padding(vertical = FcSpacing.space2).testTag("$tag-action-$index"),
                    verticalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2),
                        itemVerticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        FcText(
                            ExerciseDisplayNameResolver.resolve(null, row.exerciseID, row.displayName, metadata, preferences, locale),
                            style = FcTypography.headline, color = FcColors.textPrimary,
                        )
                        if (row.isNewRecord) FcSetRowRecordBadge()
                    }
                    FcText(
                        stringResource(
                            R.string.session_gains_progress_line,
                            row.previous.displaySummary(locale = locale),
                            row.current.displaySummary(locale = locale),
                        ),
                        style = FcTypography.caption, color = FcColors.textSecondary,
                    )
                }
            }
            gains.milestoneSessionNumber?.let {
                if (gains.rows.isNotEmpty()) FcListRowDivider()
                FcListRow(
                    stringResource(R.string.session_gains_milestone_title, it),
                    Modifier.testTag("$tag-milestone"),
                    subtitle = stringResource(R.string.session_gains_milestone_subtitle),
                )
            }
            gains.attendanceStreakWeeks?.let {
                if (gains.rows.isNotEmpty() || gains.milestoneSessionNumber != null) FcListRowDivider()
                FcListRow(
                    pluralStringResource(R.plurals.session_gains_streak_title, it, it),
                    Modifier.testTag("$tag-streak"),
                    subtitle = stringResource(R.string.session_gains_streak_subtitle),
                )
            }
        }
    }
}

package com.ignacioli.finecoach.features.history
import com.ignacioli.finecoach.core.presentation.AppLocale

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.progress.Comparison
import com.ignacioli.finecoach.core.domain.training.CompletedSession
import com.ignacioli.finecoach.core.domain.training.SessionExercise
import com.ignacioli.finecoach.core.presentation.ExerciseDisplayNameResolver
import com.ignacioli.finecoach.designsystem.*
import com.ignacioli.finecoach.navigation.S1Routes
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun HistoryListScreen(state: HistoryUiState, zone: ZoneId, onNavigate: (String) -> Unit, onBack: () -> Unit, progress: ProgressUseCases? = null) {
    val scope = rememberCoroutineScope()
    val locale = AppLocale.currentLocale()
    val listSeparator = stringResource(R.string.common_list_separator)
    var filter by remember { mutableStateOf<String?>(null) }
    var focusDraft by remember { mutableStateOf<Set<BodyPart>>(emptySet()) }
    var selecting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(listOf<SessionID>()) }
    var compared by remember { mutableStateOf<List<CompletedSession>>(emptyList()) }
    var comparison by remember { mutableStateOf<Comparison.SessionComparisonResult?>(null) }
    val metadata = state.exerciseMetadata.ifEmpty { rememberExerciseCatalogMetadata() }
    val resolvedExerciseOptions = remember(state.exerciseOptionSources, state.exerciseOptions, state.exercisePreferences, metadata, locale) {
        state.resolvedExerciseOptions(metadata, locale)
    }
    LaunchedEffect(state) { state.list() }
    val hasFilters = state.query.window != null || state.query.trainingFocus.isNotEmpty() || state.query.exerciseIDs.isNotEmpty()
    FcPlatformShell(onBack) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).testTag("history-list-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                FcPageHeader(stringResource(R.string.student_detail_history), onBack = onBack, tag = "history-list",
                    trailingTitle = stringResource(if (selecting) R.string.common_done else R.string.history_action_select),
                    trailingEnabled = !state.busy, onTrailing = {
                        if (selecting) { selecting = false; picked = emptyList(); compared = emptyList(); comparison = null }
                        else selecting = true
                    })
                if (state.studentName.isNotEmpty()) FcText(state.studentName, Modifier.testTag("history-student-name"),
                    style = FcTypography.headline, color = FcColors.textSecondary)
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                    FcFilterChip(stringResource(R.string.history_filter_date_range), state.query.window != null, Modifier.testTag("history-filter-date")) { filter = "date" }
                    FcFilterChip(stringResource(R.string.history_filter_focus), state.query.trainingFocus.isNotEmpty(), Modifier.testTag("history-filter-focus-open")) {
                        focusDraft = state.query.trainingFocus; filter = "focus"
                    }
                    FcFilterChip(stringResource(R.string.history_filter_exercise), state.query.exerciseIDs.isNotEmpty(), Modifier.testTag("history-filter-exercise")) { filter = "exercise" }
                }
                if (hasFilters) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        val summary = listOfNotNull(
                            historyFocus(state.query.trainingFocus, locale).takeIf { it.isNotEmpty() }?.let { stringResource(R.string.history_summary_focus, it) },
                            state.query.window?.let { stringResource(R.string.history_window_days, it.days) },
                            state.query.exerciseIDs.firstOrNull()?.let { resolvedExerciseOptions[it] })
                        HistoryCaption(stringResource(R.string.history_filter_summary, summary.joinToString(" · ")), Modifier.weight(1f).testTag("history-filter-summary"))
                        FcLinkButton(stringResource(R.string.history_filter_clear), Modifier.testTag("history-filter-clear"), !state.busy) {
                            scope.launch { state.list(HistoryQuery(studentID = state.studentID)) }
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().testTag("history-results"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                state.error?.let { FcText(stringResource(R.string.common_load_failed_retry), Modifier.testTag("history-error"), style = FcTypography.caption, color = FcColors.statusDestructive) }
                if (state.busy && state.records.isEmpty()) HistoryCaption(stringResource(R.string.common_loading), Modifier.testTag("history-loading"))
                else when (state.emptyState) {
                    HistoryEmptyState.noHistory -> HistoryEmpty(stringResource(R.string.history_empty_title), stringResource(R.string.history_empty_body), "history-empty")
                    HistoryEmptyState.noMatches -> HistoryEmpty(stringResource(R.string.history_no_matches_title), stringResource(R.string.history_no_matches_body), "history-no-matches")
                    null -> Unit
                }
                if (state.records.isNotEmpty()) {
                    FcSectionLabel(pluralStringResource(R.plurals.history_session_count, state.records.size, state.records.size), Modifier.testTag("history-count"))
                    Column(Modifier.fillMaxWidth()) {
                        FcListRowDivider()
                        state.records.forEach { row ->
                            val detail = state.listDetails[row.sessionID]
                            val summary = listOfNotNull(historyFocus(row.trainingFocus, locale).takeIf { it.isNotEmpty() },
                                detail?.statistics?.let { pluralStringResource(R.plurals.student_recent_completed_sets, it.completedSetCount, it.completedSetCount) },
                                detail?.statistics?.let { historyDuration(it.displayedDurationSeconds.canonicalString) }).joinToString(" · ")
                            val noActiveNote = stringResource(R.string.history_no_active_package_note)
                            FcListRow(historyDay(row.completedAtUTC, zone, locale), Modifier.testTag("history-open-${row.sessionID.value}"),
                                subtitle = listOfNotNull(summary, noActiveNote.takeIf { detail?.creditNote?.note == SessionCreditSettlementNote.noActivePackage }).joinToString("\n"), mode = FcRowMode.Action { onNavigate(S1Routes.historyDetail(row.sessionID)) })
                            if (selecting) FcButton(stringResource(if (row.sessionID in picked) R.string.history_selected else R.string.history_select_session), Modifier.testTag("history-compare-pick-${row.sessionID.value}"), !state.busy) {
                                val next = if (row.sessionID in picked) picked - row.sessionID else if (picked.size < 2) picked + row.sessionID else picked
                                picked = next
                                val student = state.studentID
                                if (next.size == 2 && progress != null && student != null) scope.launch {
                                    when (val loaded = progress.load(student)) {
                                        is ApplicationResult.Failure -> comparison = null
                                        is ApplicationResult.Success -> {
                                            val pair = next.mapNotNull { id -> loaded.value.completed.firstOrNull { it.sessionID == id } }
                                            compared = pair
                                            comparison = if (pair.size == 2) Comparison.compareSessions(pair[0], pair[1]) { ex: SessionExercise ->
                                                ExerciseDisplayNameResolver.resolve(
                                                    ex.sourceKind, ex.sourceID, ex.displayNameSnapshot.value,
                                                    metadata, state.exercisePreferences, locale,
                                                )
                                            } else null
                                        }
                                    }
                                } else { compared = emptyList(); comparison = null }
                            }
                            FcListRowDivider()
                        }
                    }
                }
            }
            comparison?.let { result ->
                Column(Modifier.fillMaxWidth().testTag("history-compare-panel"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                    FcSectionLabel(stringResource(R.string.history_compare_header, picked.size))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
                        compared.forEach { session ->
                            FcText(historyDay(session.completedAtUTC, zone, locale), Modifier.weight(1f), style = FcTypography.headline, color = FcColors.textPrimary)
                        }
                    }
                    when (result) {
                        Comparison.SessionComparisonResult.IncompatibleTrainingFocus, Comparison.SessionComparisonResult.DifferentStudent ->
                            FcText(stringResource(R.string.trends_compare_incompatible), Modifier.fillMaxWidth().testTag("history-compare-incompatible"),
                                style = FcTypography.body, color = FcColors.textPrimary)
                        is Comparison.SessionComparisonResult.Compatible -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
                            listOf(
                                Triple(result.detail.totalSetCountA, result.detail.totalRepCountA, result.detail.trainingVolumeA) to result.detail.exercisesOnlyInA,
                                Triple(result.detail.totalSetCountB, result.detail.totalRepCountB, result.detail.trainingVolumeB) to result.detail.exercisesOnlyInB,
                            ).forEach { (stats, only) ->
                                Column(Modifier.weight(1f).testTag("history-compare-column")) {
                                    FcText(stringResource(R.string.history_compare_sets, stats.first), style = FcTypography.body, color = FcColors.textPrimary)
                                    stats.second?.let { FcText(stringResource(R.string.history_compare_reps, it.canonicalString), style = FcTypography.body, color = FcColors.textPrimary) }
                                    stats.third?.let { FcText(stringResource(R.string.history_compare_volume, it.canonicalString), style = FcTypography.body, color = FcColors.textPrimary) }
                                    FcText(if (only.isEmpty()) stringResource(R.string.history_compare_same_exercises) else stringResource(R.string.history_compare_only_here, only.joinToString(listSeparator)), style = FcTypography.caption, color = FcColors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    filter?.let { panel -> FcBottomSheet(stringResource(when (panel) { "date" -> R.string.history_filter_date_range; "focus" -> R.string.history_filter_focus; else -> R.string.history_filter_exercise }), { filter = null }, subtitle = if (panel == "focus") stringResource(R.string.history_filter_focus_hint) else null, skipPartiallyExpanded = true) {
        Column(Modifier.fillMaxWidth().heightIn(max = FcComponentMetrics.row * 6).verticalScroll(rememberScrollState()).testTag("history-filter-content")) {
            when (panel) {
                "date" -> FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                    FcFilterChip(stringResource(R.string.common_all), state.query.window == null, Modifier.testTag("history-window-all")) {
                        scope.launch { state.list(state.query.copy(window = null)); filter = null }
                    }
                    HistoryWindowDays.entries.forEach { window -> FcFilterChip(stringResource(R.string.history_window_days, window.days), state.query.window == window,
                        Modifier.testTag("history-window-${window.days}")) {
                        scope.launch { state.list(state.query.copy(window = window)); filter = null }
                    } }
                }
                "focus" -> {
                    FcBodyPartPicker(focusDraft.map { BodyPart.entries.indexOf(it) }.toSet(), { index ->
                        val part = BodyPart.entries[index]; focusDraft = if (part in focusDraft) focusDraft - part else focusDraft + part
                    }, tag = "history-filter-focus")
                    FcButton(stringResource(R.string.common_done), Modifier.testTag("history-filter-done"), !state.busy) {
                        scope.launch { state.list(state.query.copy(trainingFocus = focusDraft)); filter = null }
                    }
                }
                else -> {
                    val selectedText = stringResource(R.string.history_selected)
                    FcActionRow(stringResource(R.string.history_filter_all_exercises), Modifier.testTag("history-filter-exercise-all"), detail = if (state.query.exerciseIDs.isEmpty()) selectedText else null, enabled = !state.busy) {
                        scope.launch { state.list(state.query.copy(exerciseIDs = emptySet())); filter = null }
                    }
                    resolvedExerciseOptions.entries.sortedBy { it.value }.forEach { (id, name) ->
                        FcListRowDivider()
                        FcActionRow(name, Modifier.testTag("history-filter-exercise-${id.value}"), detail = if (id in state.query.exerciseIDs) selectedText else null, enabled = !state.busy) {
                            scope.launch { state.list(state.query.copy(exerciseIDs = setOf(id))); filter = null }
                        }
                    }
                }
            }
            FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("history-filter-cancel")) { filter = null }
        }
    } }
}

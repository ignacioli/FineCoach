package com.ignacioli.finecoach.features.session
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
import com.ignacioli.finecoach.designsystem.*
import com.ignacioli.finecoach.features.history.historyDuration
import kotlinx.coroutines.launch
import com.ignacioli.finecoach.core.domain.progress.SessionGains
import com.ignacioli.finecoach.features.history.*
import com.ignacioli.finecoach.storage.repository.ExerciseRepository
import java.time.ZoneId
import java.util.Locale

class SessionSummaryUiState(val history: HistoryUseCases, val clock: AppClock,
    private val progress: ProgressUseCases? = null, private val zone: ZoneId = ZoneId.systemDefault(),
    private val exercises: ExerciseRepository? = null) {
    var gains by mutableStateOf(SessionGains()); private set
    var detail by mutableStateOf<HistoryDetail?>(null); private set
    var error by mutableStateOf<ApplicationError?>(null); private set
    var busy by mutableStateOf(false); private set
    var focus by mutableStateOf<Set<BodyPart>>(emptySet())
    var privateNote by mutableStateOf("")
    var publicSummary by mutableStateOf("")
    var exercisePreferences by mutableStateOf<Map<StableExerciseID, ExercisePreferenceRecord>>(emptyMap()); private set
    suspend fun load(id: SessionID) {
        busy = true
        gains = SessionGains()
        exercises?.searchWithPreferences("", includeHidden = true)?.let {
            if (it is ApplicationResult.Success) exercisePreferences = it.value.preferences
        }
        when (val result = history.detail(id)) {
            is ApplicationResult.Failure -> error = result.error
            is ApplicationResult.Success -> {
                val loaded = loadSessionGains(result.value, progress, zone)
                // Publish the editable content only after all entry reads have completed.
                error = null; detail = result.value
                focus = result.value.content.session.trainingFocus
                privateNote = result.value.content.session.privateCoachNote.orEmpty()
                publicSummary = result.value.content.session.studentFacingSummary.orEmpty()
                when (loaded) {
                    is ApplicationResult.Failure -> error = loaded.error
                    is ApplicationResult.Success -> gains = loaded.value
                }
            }
        }; busy = false
    }
    suspend fun save(onSaved: () -> Unit) {
        val current = detail?.content?.session ?: return
        if (busy) return
        busy = true
        when (val result = history.saveSummary(SaveCompletedSessionSummaryCommand(current.sessionID,
            current.revision, focus, publicSummary, privateNote, clock.now()))) {
            is ApplicationResult.Failure -> error = result.error
            is ApplicationResult.Success -> { detail = detail!!.copy(content = detail!!.content.copy(session = result.value)); error = null; onSaved() }
        }; busy = false
    }
}

@Composable
fun SessionSummaryScreen(state: SessionSummaryUiState, id: SessionID, onBack: () -> Unit, onSaved: () -> Unit,
    onShare: (() -> Unit)? = null, templateSlot: @Composable () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val locale = AppLocale.currentLocale()
    LaunchedEffect(id) { state.load(id) }
    FcPlatformShell({ if (!state.busy) onBack() }) {
        FcPageHeader(stringResource(R.string.summary_title), Modifier.padding(bottom = FcSpacing.space4),
            onBack = { if (!state.busy) onBack() }, tag = "summary")
        Column(Modifier.fillMaxWidth().weight(1f).imePadding()) {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(bottom = FcSpacing.space6).testTag("summary-content"),
                verticalArrangement = Arrangement.spacedBy(FcSpacing.space6)) {
                state.detail?.let { detail ->
                    FcText(stringResource(R.string.summary_duration_label, historyDuration(detail.statistics.displayedDurationSeconds.canonicalString)),
                        style = FcTypography.headline, color = FcColors.textPrimary)
                    FcText(pluralStringResource(R.plurals.summary_completed_sets, detail.statistics.completedSetCount, detail.statistics.completedSetCount), style = FcTypography.body, color = FcColors.textPrimary)
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                        FcText(stringResource(R.string.appointment_field_focus), style = FcTypography.style("callout", 400), color = FcColors.textSecondary)
                        FcBodyPartPicker(state.focus.map { BodyPart.entries.indexOf(it) }.toSet(), { index -> if (!state.busy) {
                            val part = BodyPart.entries[index]; state.focus = if (part in state.focus) state.focus - part else state.focus + part
                        } }, tag = "summary-focus")
                    }
                    SessionGainsSection(state.gains, "summary-gains", state.exercisePreferences)
                    SummaryNoteField(stringResource(R.string.student_detail_coach_notes), state.privateNote, { state.privateNote = it }, "summary-private", !state.busy)
                    SummaryNoteField(stringResource(R.string.summary_public_notes), state.publicSummary, { state.publicSummary = it }, "summary-public", !state.busy)
                    templateSlot()
                }
                state.error?.let { FcListRow(stringResource(R.string.summary_save_error), Modifier.testTag("summary-error")) }
            }
            if (state.detail != null) {
                onShare?.let { share ->
                    FcButton(stringResource(R.string.common_share), Modifier.testTag("summary-share"), !state.busy) { scope.launch { state.save(share) } }
                    FcSecondaryButton(stringResource(R.string.summary_skip_share), Modifier.testTag("summary-skip-share"), !state.busy) { scope.launch { state.save(onSaved) } }
                } ?: FcButton(stringResource(R.string.summary_save_and_close), Modifier.padding(bottom = FcSpacing.space8).testTag("summary-save"), !state.busy) {
                    scope.launch { state.save(onSaved) }
                }
            }
        }
    }
}

@Composable
private fun SummaryNoteField(title: String, value: String, onValueChange: (String) -> Unit, tag: String, enabled: Boolean) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
        FcText(title, style = FcTypography.style("callout", 400), color = FcColors.textSecondary)
        FcTextField(title, value, onValueChange, Modifier.testTag(tag), enabled = enabled,
            visualModifier = Modifier.heightIn(min = FcSpacing.space8 * 2 + FcSpacing.space6),
            singleLine = false, placeholder = "")
    }
}

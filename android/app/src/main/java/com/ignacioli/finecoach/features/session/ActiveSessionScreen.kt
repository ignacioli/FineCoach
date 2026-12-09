package com.ignacioli.finecoach.features.session
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.core.presentation.ExerciseDisplayNameResolver

import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import com.ignacioli.finecoach.core.domain.training.*
import com.ignacioli.finecoach.designsystem.*
import com.ignacioli.finecoach.features.exercises.*
import com.ignacioli.finecoach.features.templates.*
import kotlinx.coroutines.launch
import java.util.Locale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import android.provider.Settings
import android.view.HapticFeedbackConstants

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActiveSessionScreen(state: ActiveSessionUiState, id: SessionID, exercises: ExerciseUiState, templates: TemplateUiState,
    onBack: () -> Unit, onFinish: () -> Unit, recoverySlot: @Composable () -> Unit = {}, restSlot: @Composable () -> Unit = {}, students: StudentRepositoryPort? = null,
    confirmationHaptic: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    var recordPlayback by remember(id) { mutableStateOf<ActiveSessionUiState.Confirmation?>(null) }
    LaunchedEffect(state.confirmations.toList()) {
        state.consumeConfirmations().forEach { event ->
            if (confirmationHaptic != null) confirmationHaptic() else view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (event.isRecordImprovement && Settings.Global.getFloat(view.context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f) recordPlayback = event
        }
    }
    LaunchedEffect(recordPlayback) {
        if (recordPlayback != null) {
            kotlinx.coroutines.delay(FcMotion.durationEmphasisMillis.toLong()) // Expire even for an off-screen row.
            recordPlayback = null
        }
    }
    var addSheet by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var revealed by remember { mutableStateOf<String?>(null) }
    var review by remember { mutableStateOf(false) }
    var apply by remember { mutableStateOf(false) }
    var sectionForm by remember { mutableStateOf(false) }
    var section by remember { mutableStateOf<SectionRecord?>(null) }
    var editor by remember { mutableStateOf<SessionExerciseRecord?>(null) }
    var editing by remember { mutableStateOf<TrainingSetRecord?>(null) }
    var moving by remember { mutableStateOf<SessionExerciseID?>(null) }
    var confirmSection by remember { mutableStateOf<SectionRecord?>(null) }
    var deleteExercise by remember { mutableStateOf<SessionExerciseRecord?>(null) }
    val content = state.content?.takeIf { it.session.sessionID == id }
    LaunchedEffect(id, editor?.sessionExerciseID) { editor?.sessionExerciseID?.let { state.rests.selectExercise(id, it) } }
    var studentName by remember(id) { mutableStateOf("") }
    val locale = AppLocale.currentLocale()
    val studentUnavailableText = stringResource(R.string.session_student_unavailable)
    LaunchedEffect(content?.session?.studentID, studentUnavailableText) {
        content?.session?.studentID?.let { studentID ->
            state.studentDisplayName(students, studentID, studentUnavailableText)?.let { studentName = it }
        }
    }
    val back = { if (!state.busy) onBack() }
    LaunchedEffect(id) { state.load(id); editor = state.content?.exercises?.lastOrNull(); exercises.search("") }
    LaunchedEffect(state.undoableSetID) {
        val recent = state.undoableSetID
        kotlinx.coroutines.delay(4_000) // FCUndoRow.undoWindow, components.md §4.4.
        state.expireRecentUndo(recent)
    }
    val imeVisible = WindowInsets.isImeVisible
    var setInputFocused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    var wasImeVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (wasImeVisible && !imeVisible) {
            // IME may consume Back before the activity dispatcher sees it.
            if (setInputFocused) focus.clearFocus()
            state.keyboardHidden(id)
        }
        wasImeVisible = imeVisible
    }
    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(lifecycle, id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) scope.launch { state.checkpoint(interruption = true) }
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    fun change(action: suspend () -> ApplicationResult<Unit>, done: () -> Unit = {}) {
        scope.launch { if (action() is ApplicationResult.Success) done() }
    }
    fun openEditor(row: SessionExerciseRecord, set: TrainingSetRecord? = null) { editing = set; editor = row }
    Box(Modifier.fillMaxSize().imePadding().testTag("session-viewport")) {
    FcPlatformShell(back) {

        FcScrollBody(Modifier.testTag("active-session-content"),
            verticalArrangement = Arrangement.spacedBy(if (state.saveState == FcSaveState.Saved) FcSpacing.space3 else FcSpacing.space4)) {
            SessionHeader(studentName, content, state.clock, back)
            if (state.saveState != FcSaveState.Saved) SaveStatusView(state)
            recoverySlot()
            if (state.rests.end(id) != null) com.ignacioli.finecoach.notifications.RestPermissionEntry()
            state.error?.let { FcListRow(exerciseErrorTitle(it), Modifier.testTag("active-session-error")) }
            if (content != null) {
                Column(Modifier.fillMaxWidth().testTag("session-exercises"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space3)) {
                if (content.exercises.isEmpty()) FcText(stringResource(R.string.session_empty_hint), Modifier.testTag("session-empty-hint"),
                    style = FcTypography.style("callout", 400), color = FcColors.textSecondary)
                if (content.session.durationNeedsReview) FcButton(stringResource(R.string.session_review_duration), Modifier.testTag("session-review-duration"), !state.busy) { review = true }
                val catalogMetadata = exercises.metadata.ifEmpty { rememberExerciseCatalogMetadata() }
                val axis = (content.sections.map { it.orderIndex to it } + content.exercises.filter { it.sectionID == null }.map { it.orderIndex to it }).sortedBy { it.first }
                val deleteLabel = stringResource(R.string.common_delete)
                val moveSectionLabel = stringResource(R.string.session_move_to_section)
                @Composable fun exercise(row: SessionExerciseRecord) {
                    val resolvedExerciseName = ExerciseDisplayNameResolver.resolve(
                        row.sourceKind, row.sourceID, row.displayNameSnapshot, catalogMetadata, exercises.preferences, locale,
                    )
                    Column(Modifier.fillMaxWidth()) {
                    val exerciseTag = "session-exercise-${row.sessionExerciseID.value}"
                    SessionSwipeRow("$exerciseTag-swipe", revealed == exerciseTag, !state.busy, { revealed = if (it) exerciseTag else null },
                        buildList {
                            add(SessionSwipeAction(deleteLabel, "session-exercise-delete", destructive = true) {
                                if (row.sets.any { it.state == SetRecordingState.completed }) deleteExercise = row
                                else scope.launch { state.removeExercise(row.sessionExerciseID, false) }
                            })
                            if (content.sections.isNotEmpty()) add(SessionSwipeAction(moveSectionLabel, "session-exercise-move") { moving = row.sessionExerciseID })
                        }) {
                        SessionExerciseHeader(row, state.previous[row.sessionExerciseID], state.previousCounts[row.sessionExerciseID] ?: 0, editor?.sessionExerciseID == row.sessionExerciseID, !state.busy, resolvedExerciseName) { openEditor(row) }
                    }
                    row.sets.sortedBy { it.orderIndex }.forEachIndexed { index, set ->
                        val deleted = state.deleted
                        if (deleted?.sessionExerciseID == row.sessionExerciseID && deleted.orderIndex.toInt() == index)
                            FcUndoRow(stringResource(R.string.session_set_deleted_undo, index + 1), tag = "session-deleted") { scope.launch { state.restoreSet() } }
                        val setTag = "session-set-${set.trainingSetID.value}"
                        val removeSet = {
                            scope.launch { state.deleteSet(set.toDomain()); if (state.error == null && editing?.trainingSetID == set.trainingSetID) { editor = null; editing = null } }
                            Unit
                        }
                        SessionSwipeRow("$setTag-swipe", revealed == setTag, !state.busy, { revealed = if (it) setTag else null },
                            listOf(SessionSwipeAction(deleteLabel, "session-set-delete", destructive = true, run = removeSet)),
                            onFullSwipe = if (set.state != SetRecordingState.completed) removeSet else null) {
                        FcSetRow(index + 1, set.toDomain().displaySummary(locale = locale), set.state == SetRecordingState.completed,
                            set.state == SetRecordingState.pending,
                            { change({ state.confirmSet(set.trainingSetID) }) },
                            { openEditor(row, set) }, Modifier.testTag("session-set-${set.trainingSetID.value}"), !state.busy, "session-set-${set.trainingSetID.value}",
                            onUndo = if (state.undoableSetID == set.trainingSetID) ({ scope.launch { state.undoRecentSet(); if (state.error == null) { editor = row; editing = null } }; Unit }) else null,
                            isNewRecord = set.trainingSetID in state.gains.recordHolderSetIDs,
                            recordFloatSequence = recordPlayback?.takeIf { it.setID == set.trainingSetID }?.sequence)
                        }
                        if (editor?.sessionExerciseID == row.sessionExerciseID && editing?.trainingSetID == set.trainingSetID) {
                            Spacer(Modifier.height(FcSpacing.space3))
                            key(set.trainingSetID) { SetEditor(state, row, set,
                                row.sourceID?.let { exercises.preference(it).isUnilateral } == true,
                                row.sourceID?.let { exercises.preference(it).isAssisted } == true, onInputFocusChanged = { setInputFocused = it }) { editing = null } }
                        }
                    }
                    if (state.deleted?.sessionExerciseID == row.sessionExerciseID && state.deleted!!.orderIndex.toInt() >= row.sets.size)
                        FcUndoRow(stringResource(R.string.session_set_deleted_undo, state.deleted!!.orderIndex.toInt() + 1), tag = "session-deleted") { scope.launch { state.restoreSet() } }
                    if (editor?.sessionExerciseID == row.sessionExerciseID && editing == null) {
                        Spacer(Modifier.height(FcSpacing.space3))
                        key(row.sessionExerciseID, "new") { SetEditor(state, row, null,
                            row.sourceID?.let { exercises.preference(it).isUnilateral } == true,
                            row.sourceID?.let { exercises.preference(it).isAssisted } == true, onInputFocusChanged = { setInputFocused = it }) { editor = null } }
                    }
                    Spacer(Modifier.height(if (editor?.sessionExerciseID == row.sessionExerciseID) FcSpacing.space1 else FcSpacing.space4))
                    FcListRowDivider(Modifier.testTag("session-divider-${row.sessionExerciseID.value}"))
                    }
                }
                val deleteSectionLabel = stringResource(R.string.session_delete_section)
                axis.forEach { (_, item) -> when (item) {
                    is SectionRecord -> {
                        val sectionTag = "session-section-${item.sectionID.value}"
                        SessionSwipeRow("$sectionTag-swipe", revealed == sectionTag, !state.busy, { revealed = if (it) sectionTag else null },
                            listOf(SessionSwipeAction(deleteSectionLabel, "session-section-delete", destructive = true) {
                                if (content.exercises.none { it.sectionID == item.sectionID })
                                    change({ state.deleteSection(item.sectionID, false) })
                                else confirmSection = item
                            })) {
                            FcText(item.name, Modifier.fillMaxWidth().heightIn(min = FcComponentMetrics.touch).testTag(sectionTag),
                                style = FcTypography.sectionLabel, color = FcColors.textSecondary)
                        }
                        content.exercises.filter { it.sectionID == item.sectionID }.sortedBy { it.orderIndex }.forEach { exercise(it) }
                    }
                    is SessionExerciseRecord -> exercise(item)
                } }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space6 + FcSpacing.space1)) {
                    FcLinkButton(stringResource(R.string.session_add_exercise_link), Modifier.testTag("session-add-exercise"), !state.busy) { addSheet = true }
                    FcLinkButton(stringResource(R.string.session_add_section_link), Modifier.testTag("session-add-section"), !state.busy) { section = null; sectionForm = true }
                }
                }
            }
        }
        if (!imeVisible) FcPinnedAction(above = {
            restSlot()
            RestTimerView(state.rests, id, state.clock, !WindowInsets.isImeVisible)
        }) {
        FcButton(stringResource(R.string.session_finish), Modifier.testTag("session-finish"), content != null && !state.busy && state.saveState != FcSaveState.Failed,
            labelModifier = Modifier) {
            onFinish()
        }
        }
        if (imeVisible && setInputFocused) Spacer(Modifier.height(FcComponentMetrics.touch))
    }
    if (imeVisible && setInputFocused) {
        FcKeyboardAccessoryRow(Modifier.align(Alignment.BottomCenter).testTag("session-keyboard-done")) {
            keyboard?.hide(); focus.clearFocus()
        }
    }
    }
    if (addSheet) FcBottomSheet(stringResource(R.string.session_add_exercise_button), { addSheet = false }, skipPartiallyExpanded = true) {
        Row(Modifier.fillMaxWidth().testTag("session-add-tabs"), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
            FcFilterChip(stringResource(R.string.session_tab_library), true, Modifier.testTag("session-add-library")) { addSheet = false; picker = true }
            FcFilterChip(stringResource(R.string.session_tab_template), false, Modifier.testTag("session-apply-template")) { addSheet = false; apply = true }
        }
        FcLinkButton(stringResource(R.string.common_cancel), Modifier.testTag("session-add-cancel")) { addSheet = false }
    }
    if (picker) ExercisePicker(exercises, { selection ->
        val result = state.addExercise(selection)
        if (result is ApplicationResult.Success) { editor = state.content?.exercises?.lastOrNull(); editing = null }
        result
    }, studentID = content?.session?.studentID, onTemplate = { picker = false; apply = true }) { picker = false }
    if (apply && content != null) ApplyTemplateSheet(templates, content.session, state::accept) { apply = false }
    if (sectionForm) {
        var name by remember(section) { mutableStateOf(section?.name ?: "") }
        FcBottomSheet(stringResource(if (section == null) R.string.session_new_section else R.string.session_rename_section), { if (!state.busy) sectionForm = false }, skipPartiallyExpanded = true) {
            Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).testTag("session-section-form-content")) {
                FcTextField(stringResource(R.string.session_section_name), name, { name = it }, Modifier.testTag("session-section-name"))
                state.error?.let { FcListRow(exerciseErrorTitle(it)) }
                FcButton(stringResource(R.string.session_new_section), Modifier.testTag("session-section-save"), !state.busy) {
                    change({ state.saveSection(section?.sectionID, name) }) { sectionForm = false }
                }
                FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("session-section-cancel"), !state.busy) { sectionForm = false }
            }
        }
    }
    if (moving != null && content != null) FcBottomSheet(stringResource(R.string.session_move_to_section), { moving = null }, skipPartiallyExpanded = true) {
        Column(Modifier.fillMaxWidth().heightIn(max = FcComponentMetrics.row * 6).verticalScroll(rememberScrollState())) {
            val unsectionedLabel = stringResource(R.string.session_unsectioned)
            (listOf<SectionRecord?>(null) + content.sections).forEach { target ->
                FcActionRow(target?.name ?: unsectionedLabel, Modifier.testTag("session-move-${target?.sectionID?.value ?: "unsectioned"}"), enabled = !state.busy) {
                    change({ state.moveExercise(moving!!, target?.sectionID) }) { moving = null }
                }
            }
            FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("session-move-cancel")) { moving = null }
        }
    }
    confirmSection?.let { row ->
        val movedCount = content?.exercises?.count { it.sectionID == row.sectionID } ?: 0
        FcConfirmationDialog(
            stringResource(R.string.session_delete_section_title, row.name),
            pluralStringResource(R.plurals.session_delete_section_message, movedCount, movedCount),
            stringResource(R.string.session_delete_section),
            { change({ state.deleteSection(row.sectionID, true) }) { confirmSection = null } },
            { if (!state.busy) confirmSection = null },
            cancelTitle = stringResource(R.string.common_cancel),
            tag = "session-delete-section-confirm",
        )
    }
    deleteExercise?.let { row ->
        FcPlatformShell({ if (!state.busy) deleteExercise = null }) {
            FcText(stringResource(R.string.session_delete_exercise), Modifier.fillMaxWidth().testTag("session-delete-exercise-title"),
                style = FcTypography.titleLarge, color = FcColors.textPrimary)
            FcListRow(stringResource(R.string.session_delete_exercise_message))
            state.error?.let { FcListRow(exerciseErrorTitle(it)) }
            FcButton(stringResource(R.string.session_delete_exercise), Modifier.testTag("session-delete-exercise-confirm"), !state.busy) {
                scope.launch { if (state.removeExercise(row.sessionExerciseID, true) is ApplicationResult.Success) deleteExercise = null }
            }
            FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("session-delete-exercise-cancel"), !state.busy) { deleteExercise = null }
        }
    }
    if (review) SessionRecoveryReview(state, { review = false }, { review = false })
}

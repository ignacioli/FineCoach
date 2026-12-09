package com.ignacioli.finecoach.features.students

import com.ignacioli.finecoach.designsystem.FcText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.ApplicationResult
import com.ignacioli.finecoach.core.application.HistoryRepositoryPort
import com.ignacioli.finecoach.core.application.SessionRepositoryPort
import com.ignacioli.finecoach.core.application.StudentRecord
import com.ignacioli.finecoach.core.application.StudentUseCases
import com.ignacioli.finecoach.core.domain.common.StudentID
import com.ignacioli.finecoach.core.domain.common.StudentLifecycle
import com.ignacioli.finecoach.core.domain.common.StudentSex
import com.ignacioli.finecoach.core.domain.common.ValidatedText
import com.ignacioli.finecoach.core.domain.student.StudentDraft
import com.ignacioli.finecoach.designsystem.FcActionRow
import com.ignacioli.finecoach.designsystem.FcButton
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcComponentMetrics
import com.ignacioli.finecoach.designsystem.FcFilterChip
import com.ignacioli.finecoach.designsystem.FcLabelValueRow
import com.ignacioli.finecoach.designsystem.FcLinkButton
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPageHeader
import com.ignacioli.finecoach.designsystem.FcPlatformShell
import com.ignacioli.finecoach.designsystem.FcSectionLabel
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcTypography
import com.ignacioli.finecoach.navigation.S1Routes
import kotlinx.coroutines.launch

sealed interface StudentEditorMode {
    data object FirstCreate : StudentEditorMode
    data object Add : StudentEditorMode
    data class Edit(val studentID: StudentID) : StudentEditorMode
}

private enum class StudentManagementOverlay {
    Archive,
    Delete,
}

data class StudentEditorUiState(
    val mode: StudentEditorMode,
    val draft: StudentDraft = StudentDraft(),
    val lifecycle: StudentLifecycle? = null,
    val nameError: String? = null,
    val nameErrorKind: StudentUiErrorKind? = null,
    val sexError: String? = null,
    val sexErrorKind: StudentUiErrorKind? = null,
    val saveError: String? = null,
    val saveErrorKind: StudentUiErrorKind? = null,
    val isSaving: Boolean = false,
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
) {
    val showsSkip: Boolean
        get() = mode is StudentEditorMode.FirstCreate

    val editingStudentID: StudentID?
        get() = (mode as? StudentEditorMode.Edit)?.studentID
}

class StudentEditorViewModel(
    val mode: StudentEditorMode,
    val useCases: StudentUseCases,
    existing: StudentRecord? = null,
) {
    var uiState by mutableStateOf(
        StudentEditorUiState(
            mode = mode,
            draft = existing?.toDraft() ?: StudentDraft(),
            lifecycle = existing?.lifecycle,
            hasLoaded = existing != null || mode !is StudentEditorMode.Edit,
        ),
    )
        private set

    private var activeOps by mutableIntStateOf(0)
    val isIdle: Boolean get() = activeOps == 0 && !uiState.isLoading && !uiState.isSaving

    suspend fun loadIfNeeded() {
        val editMode = mode as? StudentEditorMode.Edit ?: return
        activeOps += 1
        uiState = uiState.copy(isLoading = true)
        try {
            when (val res = useCases.find(editMode.studentID)) {
                is ApplicationResult.Failure -> {
                    uiState = uiState.copy(
                        isLoading = false,
                        saveError = StudentPresentation.errorMessage(res.error),
                        saveErrorKind = StudentPresentation.errorKind(res.error),
                    )
                }
                is ApplicationResult.Success -> {
                    val record = res.value
                    if (record == null) {
                        uiState = uiState.copy(
                            isLoading = false,
                            saveError = StudentPresentation.GENERIC_ERROR,
                            saveErrorKind = StudentUiErrorKind.Generic,
                        )
                    } else {
                        uiState = uiState.copy(
                            draft = record.toDraft(),
                            lifecycle = record.lifecycle,
                            isLoading = false,
                            hasLoaded = true,
                            saveError = null,
                            saveErrorKind = null,
                        )
                    }
                }
            }
        } finally {
            activeOps = maxOf(0, activeOps - 1)
        }
    }

    fun updateDisplayName(value: String) {
        uiState = uiState.copy(
            draft = uiState.draft.copy(displayName = value),
            nameError = null,
            nameErrorKind = null,
            saveError = null,
            saveErrorKind = null,
        )
    }

    fun updateSex(sex: StudentSex) {
        uiState = uiState.copy(
            draft = uiState.draft.copy(sex = sex),
            sexError = null,
            sexErrorKind = null,
            saveError = null,
            saveErrorKind = null,
        )
    }

    fun updateTrainingGoal(value: String) {
        uiState = uiState.copy(
            draft = uiState.draft.copy(trainingGoal = value),
            saveError = null,
            saveErrorKind = null,
        )
    }

    fun updatePhone(value: String) {
        uiState = uiState.copy(
            draft = uiState.draft.copy(phone = value),
            saveError = null,
            saveErrorKind = null,
        )
    }

    fun updateWechatID(value: String) {
        uiState = uiState.copy(
            draft = uiState.draft.copy(wechatID = value),
            saveError = null,
            saveErrorKind = null,
        )
    }

    fun updatePrivateCoachNote(value: String) {
        uiState = uiState.copy(
            draft = uiState.draft.copy(privateCoachNote = value),
            saveError = null,
            saveErrorKind = null,
        )
    }

    fun updateInjuryNotes(value: String) {
        uiState = uiState.copy(
            draft = uiState.draft.copy(injuryNotes = value),
            saveError = null,
            saveErrorKind = null,
        )
    }

    suspend fun save(): StudentRecord? {
        val currentDraft = uiState.draft
        var nextNameError: String? = null
        var nextNameErrorKind: StudentUiErrorKind? = null
        var nextSexError: String? = null
        var nextSexErrorKind: StudentUiErrorKind? = null
        var nextSaveError: String? = null
        var nextSaveErrorKind: StudentUiErrorKind? = null

        try {
            val validatedName = ValidatedText.parse(currentDraft.displayName, allowEmpty = true)
            if (validatedName.isEmpty) {
                nextNameError = StudentPresentation.NAME_REQUIRED_ERROR
                nextNameErrorKind = StudentUiErrorKind.NameRequired
            }
        } catch (_: IllegalArgumentException) {
            nextSaveError = StudentPresentation.TEXT_TOO_LONG_ERROR
            nextSaveErrorKind = StudentUiErrorKind.TextTooLong
        }

        if (currentDraft.sex == null) {
            nextSexError = StudentPresentation.SEX_REQUIRED_ERROR
            nextSexErrorKind = StudentUiErrorKind.SexRequired
        }

        if (nextNameError != null || nextSexError != null || nextSaveError != null) {
            uiState = uiState.copy(
                nameError = nextNameError,
                nameErrorKind = nextNameErrorKind,
                sexError = nextSexError,
                sexErrorKind = nextSexErrorKind,
                saveError = nextSaveError,
                saveErrorKind = nextSaveErrorKind,
            )
            return null
        }

        activeOps += 1
        uiState = uiState.copy(
            nameError = null,
            nameErrorKind = null,
            sexError = null,
            sexErrorKind = null,
            saveError = null,
            saveErrorKind = null,
            isSaving = true,
        )
        return try {
            val result = when (val currentMode = mode) {
                StudentEditorMode.FirstCreate, StudentEditorMode.Add -> useCases.create(currentDraft)
                is StudentEditorMode.Edit -> useCases.update(currentMode.studentID, currentDraft)
            }
            when (result) {
                is ApplicationResult.Failure -> {
                    uiState = uiState.copy(
                        isSaving = false,
                        saveError = StudentPresentation.errorMessage(result.error),
                        saveErrorKind = StudentPresentation.errorKind(result.error),
                    )
                    null
                }
                is ApplicationResult.Success -> {
                    uiState = uiState.copy(
                        isSaving = false,
                        lifecycle = result.value.lifecycle,
                        saveError = null,
                        saveErrorKind = null,
                    )
                    result.value
                }
            }
        } finally {
            activeOps = maxOf(0, activeOps - 1)
        }
    }
}

private fun StudentRecord.toDraft(): StudentDraft = StudentDraft(
    displayName = displayName,
    sex = sex,
    trainingGoal = trainingGoal.orEmpty(),
    injuryNotes = injuryNotes.orEmpty(),
    privateCoachNote = privateCoachNote.orEmpty(),
    phone = phone.orEmpty(),
    wechatID = wechatID.orEmpty(),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentEditorScreen(
    viewModel: StudentEditorViewModel,
    onCancel: () -> Unit,
    onSaved: (StudentRecord?) -> Unit,
    onArchived: () -> Unit = onCancel,
    onDeleted: () -> Unit = {},
    onRoute: (String) -> Unit = {},
    sessionRepository: SessionRepositoryPort? = null,
    historyRepository: HistoryRepositoryPort? = null,
    appointments: com.ignacioli.finecoach.core.application.AppointmentUseCases? = null,
    makeDeleteViewModel: ((StudentID) -> DeleteStudentViewModel)? = null,
    autoLoad: Boolean = true,
    insets: WindowInsets = WindowInsets.safeDrawing,
) {
    var overlay by remember { mutableStateOf<StudentManagementOverlay?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel, autoLoad) {
        if (autoLoad && !viewModel.uiState.hasLoaded) {
            viewModel.loadIfNeeded()
        }
    }

    val state = viewModel.uiState
    val editingStudentID = state.editingStudentID

    if (editingStudentID != null && overlay != null) {
        when (overlay) {
            StudentManagementOverlay.Archive -> {
                StudentArchiveConfirmationView(
                    studentID = editingStudentID,
                    useCases = viewModel.useCases,
                    onCancel = { overlay = null },
                    onArchived = {
                        overlay = null
                        onArchived()
                    },
                    insets = insets,
                )
            }
            StudentManagementOverlay.Delete -> {
                val deleteViewModel = remember(editingStudentID, viewModel.useCases, sessionRepository, historyRepository, appointments, makeDeleteViewModel) {
                    makeDeleteViewModel?.invoke(editingStudentID) ?: StudentFeatureFactory.deleteViewModel(
                        studentID = editingStudentID,
                        useCases = viewModel.useCases,
                        sessionRepository = sessionRepository,
                        historyRepository = historyRepository,
                        appointments = appointments,
                    )
                }
                DeleteStudentScreen(
                    viewModel = deleteViewModel,
                    onFinish = { finish ->
                        overlay = null
                        when (finish) {
                            DeleteStudentFinish.Cancelled -> Unit
                            DeleteStudentFinish.Deleted -> {
                                onDeleted()
                            }
                            is DeleteStudentFinish.ContinueTraining -> {
                                finish.sessionID?.let { sessionID ->
                                    onRoute(S1Routes.activeSession(sessionID))
                                }
                            }
                        }
                    },
                    insets = insets,
                )
            }
            null -> Unit
        }
        return
    }

    val chipVerticalSpacing = FcSpacing.space2 - (FcComponentMetrics.touch - (FcSpacing.space8 - FcSpacing.space1 / 2))

    FcPlatformShell(
        onBack = onCancel,
        insets = insets,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag(StudentTestTags.EDITOR_ROOT),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = FcSpacing.space6),
            ) {
                val editorTitle = stringResource(
                    when (state.mode) {
                        StudentEditorMode.FirstCreate -> R.string.student_editor_title_first
                        StudentEditorMode.Add -> R.string.student_editor_title_add
                        is StudentEditorMode.Edit -> R.string.student_editor_title_edit
                    },
                )
                val requiredPlaceholder = stringResource(R.string.common_required)
                val optionalPlaceholder = stringResource(R.string.common_optional)
                FcPageHeader(
                    title = editorTitle,
                    modifier = Modifier
                        .padding(bottom = FcSpacing.space4)
                        .testTag(StudentTestTags.EDITOR_HEADER),
                    onBack = onCancel,
                    tag = StudentTestTags.EDITOR_HEADER,
                )
                FcListRowDivider()

                StudentInlineFieldRow(
                    label = stringResource(R.string.student_editor_name),
                    placeholder = requiredPlaceholder,
                    value = state.draft.displayName,
                    onValueChange = viewModel::updateDisplayName,
                    rowTag = StudentTestTags.EDITOR_ROW_NAME,
                    inputTag = StudentTestTags.EDITOR_NAME,
                    enabled = !state.isSaving,
                )
                EditorErrorText(
                    message = state.nameErrorKind?.let { stringResource(it.resId) } ?: state.nameError,
                    tag = StudentTestTags.EDITOR_NAME_ERROR,
                )
                FcListRowDivider()

                FcLabelValueRow(
                    label = stringResource(R.string.student_detail_sex),
                    modifier = Modifier.testTag(StudentTestTags.EDITOR_ROW_SEX),
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2),
                        verticalArrangement = Arrangement.spacedBy(chipVerticalSpacing),
                    ) {
                        listOf(
                            StudentSex.male,
                            StudentSex.female,
                            StudentSex.other,
                            StudentSex.undisclosed,
                        ).forEach { sex ->
                            FcFilterChip(
                                title = StudentSexPresentation.title(sex),
                                selected = state.draft.sex == sex,
                                modifier = Modifier.testTag(StudentTestTags.sexIdentifier(sex)),
                                onClick = { viewModel.updateSex(sex) },
                            )
                        }
                    }
                }
                EditorErrorText(
                    message = state.sexErrorKind?.let { stringResource(it.resId) } ?: state.sexError,
                    tag = StudentTestTags.EDITOR_SEX_ERROR,
                )
                FcListRowDivider()

                StudentInlineFieldRow(
                    label = stringResource(R.string.student_editor_training_goal),
                    placeholder = optionalPlaceholder,
                    value = state.draft.trainingGoal,
                    onValueChange = viewModel::updateTrainingGoal,
                    rowTag = StudentTestTags.EDITOR_ROW_GOAL,
                    inputTag = StudentTestTags.EDITOR_GOAL,
                    enabled = !state.isSaving,
                )
                FcListRowDivider()

                StudentInlineFieldRow(
                    label = stringResource(R.string.student_detail_phone),
                    placeholder = optionalPlaceholder,
                    value = state.draft.phone,
                    onValueChange = viewModel::updatePhone,
                    rowTag = StudentTestTags.EDITOR_ROW_PHONE,
                    inputTag = StudentTestTags.EDITOR_PHONE,
                    enabled = !state.isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
                FcListRowDivider()

                StudentInlineFieldRow(
                    label = stringResource(R.string.student_detail_wechat),
                    placeholder = optionalPlaceholder,
                    value = state.draft.wechatID,
                    onValueChange = viewModel::updateWechatID,
                    rowTag = StudentTestTags.EDITOR_ROW_WECHAT,
                    inputTag = StudentTestTags.EDITOR_WECHAT,
                    enabled = !state.isSaving,
                )
                FcListRowDivider()

                StudentInlineFieldRow(
                    label = stringResource(R.string.student_detail_coach_notes),
                    placeholder = optionalPlaceholder,
                    value = state.draft.privateCoachNote,
                    onValueChange = viewModel::updatePrivateCoachNote,
                    rowTag = StudentTestTags.EDITOR_ROW_PRIVATE_NOTE,
                    inputTag = StudentTestTags.EDITOR_PRIVATE_NOTE,
                    enabled = !state.isSaving,
                    singleLine = false,
                )
                FcListRowDivider()

                StudentInlineFieldRow(
                    label = stringResource(R.string.student_detail_precautions),
                    placeholder = optionalPlaceholder,
                    value = state.draft.injuryNotes,
                    onValueChange = viewModel::updateInjuryNotes,
                    rowTag = StudentTestTags.EDITOR_ROW_INJURY_NOTES,
                    inputTag = StudentTestTags.EDITOR_INJURY_NOTES,
                    enabled = !state.isSaving,
                    singleLine = false,
                )
                FcListRowDivider()

                FcText(
                    text = stringResource(R.string.student_detail_contacts_disclaimer),
                    modifier = Modifier.padding(top = FcSpacing.space3),
                    style = FcTypography.caption,
                    color = FcColors.textSecondary,
                )

                EditorErrorText(
                    message = state.saveErrorKind?.let { stringResource(it.resId) } ?: state.saveError,
                    tag = StudentTestTags.EDITOR_SAVE_ERROR,
                )

                if (editingStudentID != null) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        FcSectionLabel(
                            title = stringResource(R.string.student_editor_manage),
                            modifier = Modifier.padding(top = FcSpacing.space6, bottom = FcSpacing.space2),
                        )
                        FcListRowDivider()
                        if (state.lifecycle == StudentLifecycle.active) {
                            FcActionRow(
                                title = stringResource(R.string.student_editor_archive_student),
                                modifier = Modifier.testTag(StudentTestTags.DETAIL_ARCHIVE),
                                detail = stringResource(R.string.student_editor_archive_detail),
                                onClick = { overlay = StudentManagementOverlay.Archive },
                            )
                            FcListRowDivider()
                        }
                        FcActionRow(
                            title = stringResource(R.string.student_editor_delete_permanently),
                            modifier = Modifier.testTag(StudentTestTags.DETAIL_DELETE),
                            detail = stringResource(R.string.student_editor_delete_detail),
                            destructive = true,
                            trash = painterResource(R.drawable.ic_ms_delete),
                            onClick = { overlay = StudentManagementOverlay.Delete },
                        )
                        FcListRowDivider()
                    }
                }

                if (state.showsSkip) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = FcSpacing.space4),
                        contentAlignment = Alignment.Center,
                    ) {
                        FcLinkButton(
                            title = stringResource(R.string.student_editor_skip),
                            modifier = Modifier.testTag(StudentTestTags.EDITOR_SKIP),
                            onClick = { onSaved(null) },
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FcColors.surfacePage)
                    .padding(vertical = FcSpacing.space2),
            ) {
                FcButton(
                    title = stringResource(R.string.student_editor_save),
                    modifier = Modifier.testTag(StudentTestTags.EDITOR_SAVE),
                    enabled = !state.isSaving,
                    onClick = {
                        scope.launch {
                            val saved = viewModel.save()
                            if (saved != null) {
                                onSaved(saved)
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun EditorErrorText(
    message: String?,
    tag: String,
) {
    if (message != null) {
        FcText(
            text = message,
            modifier = Modifier
                .padding(bottom = FcSpacing.space2)
                .testTag(tag),
            style = FcTypography.caption,
            color = FcColors.statusDestructive,
        )
    }
}

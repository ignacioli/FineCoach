package com.ignacioli.finecoach.features.students

import com.ignacioli.finecoach.designsystem.FcText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.ApplicationErrorCode
import com.ignacioli.finecoach.core.application.ApplicationResult
import com.ignacioli.finecoach.core.application.HistoryQuery
import com.ignacioli.finecoach.core.application.HistoryRepositoryPort
import com.ignacioli.finecoach.core.application.SessionRepositoryPort
import com.ignacioli.finecoach.core.application.StudentUseCases
import com.ignacioli.finecoach.core.domain.common.SessionID
import com.ignacioli.finecoach.core.domain.common.StudentID
import com.ignacioli.finecoach.designsystem.FcButton
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcLinkButton
import com.ignacioli.finecoach.designsystem.FcPlatformShell
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcTextField
import com.ignacioli.finecoach.designsystem.FcTypography
import kotlinx.coroutines.launch

sealed interface DeleteStudentFinish {
    data object Cancelled : DeleteStudentFinish
    data object Deleted : DeleteStudentFinish
    data class ContinueTraining(val sessionID: SessionID?) : DeleteStudentFinish
}

data class StudentDeletionImpact(
    val displayName: String,
    val completedSessionCount: Int?,
    val hasInProgressSession: Boolean,
    val inProgressSessionID: SessionID? = null,
    val appointmentCount: Int? = null,
)

data class DeleteStudentUiState(
    val impact: StudentDeletionImpact? = null,
    val typedName: String = "",
    val errorMessage: String? = null,
    val errorKind: StudentUiErrorKind? = null,
    val didDelete: Boolean = false,
    val isLoading: Boolean = false,
    val isDeleting: Boolean = false,
) {
    val canConfirmDelete: Boolean
        get() {
            val current = impact ?: return false
            if (current.hasInProgressSession || isDeleting || didDelete) return false
            return StudentPresentation.namesMatch(current.displayName, typedName)
        }
}

class DeleteStudentViewModel(
    val studentID: StudentID,
    val useCases: StudentUseCases,
    val sessionRepository: SessionRepositoryPort? = null,
    val historyRepository: HistoryRepositoryPort? = null,
    val appointments: com.ignacioli.finecoach.core.application.AppointmentUseCases? = null,
) {
    var uiState by mutableStateOf(DeleteStudentUiState())
        private set

    private var activeOps by mutableIntStateOf(0)
    val isIdle: Boolean get() = activeOps == 0 && !uiState.isLoading && !uiState.isDeleting

    suspend fun load() {
        activeOps += 1
        uiState = uiState.copy(isLoading = true)
        try {
            val studentRes = useCases.find(studentID)
            if (studentRes is ApplicationResult.Failure) {
                uiState = uiState.copy(
                    isLoading = false,
                    errorMessage = StudentPresentation.errorMessage(studentRes.error),
                    errorKind = StudentPresentation.errorKind(studentRes.error),
                )
                return
            }
            val student = (studentRes as ApplicationResult.Success).value
            if (student == null) {
                uiState = uiState.copy(
                    isLoading = false,
                    errorMessage = StudentPresentation.GENERIC_ERROR,
                    errorKind = StudentUiErrorKind.Generic,
                )
                return
            }

            val activeSession = (sessionRepository?.active(studentID) as? ApplicationResult.Success)?.value
            val completedCount = historyRepository?.let { history ->
                (history.list(HistoryQuery(studentID = studentID)) as? ApplicationResult.Success)?.value?.size
            }

            val appointmentCount = appointments?.let { cases ->
                when (val result = cases.all()) {
                    is ApplicationResult.Failure -> {
                        uiState = uiState.copy(
                            isLoading = false,
                            impact = null,
                            errorMessage = StudentPresentation.DELETE_APPOINTMENTS_LOAD_ERROR,
                            errorKind = StudentUiErrorKind.DeleteAppointmentsLoad,
                        )
                        return
                    }
                    is ApplicationResult.Success -> result.value.count { it.studentID == studentID }
                }
            }
            uiState = uiState.copy(
                impact = StudentDeletionImpact(
                    displayName = student.displayName,
                    completedSessionCount = completedCount,
                    appointmentCount = appointmentCount,
                    hasInProgressSession = activeSession != null,
                    inProgressSessionID = activeSession?.sessionID,
                ),
                isLoading = false,
                errorMessage = null,
                errorKind = null,
            )
        } finally {
            activeOps = maxOf(0, activeOps - 1)
        }
    }

    fun updateTypedName(value: String) {
        uiState = uiState.copy(
            typedName = value,
            errorMessage = null,
            errorKind = null,
        )
    }

    suspend fun archive(): Boolean {
        uiState = uiState.copy(isDeleting = true, errorMessage = null, errorKind = null)
        return when (val result = useCases.archive(studentID)) {
            is ApplicationResult.Success -> {
                uiState = uiState.copy(isDeleting = false)
                true
            }
            is ApplicationResult.Failure -> {
                uiState = uiState.copy(
                    isDeleting = false,
                    errorMessage = StudentPresentation.errorMessage(result.error),
                    errorKind = StudentPresentation.errorKind(result.error),
                )
                false
            }
        }
    }

    suspend fun confirmDelete(): Boolean {
        activeOps += 1
        uiState = uiState.copy(isDeleting = true, errorMessage = null, errorKind = null)
        return try {
            val currentImpact = uiState.impact
            when (val res = useCases.delete(studentID, uiState.typedName)) {
                is ApplicationResult.Success -> {
                    uiState = uiState.copy(
                        didDelete = true,
                        isDeleting = false,
                        errorMessage = null,
                        errorKind = null,
                    )
                    true
                }
                is ApplicationResult.Failure -> {
                    if (res.error.code == ApplicationErrorCode.invalidState) {
                        val freshStudent = (useCases.find(studentID) as? ApplicationResult.Success)?.value
                        val expectedName = freshStudent?.displayName ?: currentImpact?.displayName.orEmpty()
                        if (expectedName.isNotEmpty() && StudentPresentation.namesMatch(expectedName, uiState.typedName)) {
                            val activeSession = (sessionRepository?.active(studentID) as? ApplicationResult.Success)?.value
                            val updatedImpact = (currentImpact ?: StudentDeletionImpact(expectedName, null, true)).copy(
                                displayName = expectedName,
                                hasInProgressSession = true,
                                inProgressSessionID = activeSession?.sessionID,
                            )
                            uiState = uiState.copy(
                                impact = updatedImpact,
                                isDeleting = false,
                                errorMessage = null,
                                errorKind = null,
                            )
                        } else {
                            uiState = uiState.copy(
                                isDeleting = false,
                                errorMessage = StudentPresentation.DELETE_NAME_MISMATCH_ERROR,
                                errorKind = StudentUiErrorKind.DeleteNameMismatch,
                            )
                        }
                    } else {
                        uiState = uiState.copy(
                            isDeleting = false,
                            errorMessage = StudentPresentation.errorMessage(res.error),
                            errorKind = StudentPresentation.errorKind(res.error),
                        )
                    }
                    false
                }
            }
        } finally {
            activeOps = maxOf(0, activeOps - 1)
        }
    }
}

@Composable
fun StudentArchiveConfirmationView(
    studentID: StudentID,
    useCases: StudentUseCases,
    onCancel: () -> Unit,
    onArchived: () -> Unit,
    insets: WindowInsets = WindowInsets.safeDrawing,
) {
    val state = remember(studentID, useCases) { DeleteStudentViewModel(studentID, useCases) }
    val errorMessage = state.uiState.errorKind?.let { stringResource(it.resId) } ?: state.uiState.errorMessage
    val isArchiving = state.uiState.isDeleting
    val scope = rememberCoroutineScope()

    FcPlatformShell(
        onBack = onCancel,
        insets = insets,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = FcSpacing.space4)
                .testTag(StudentTestTags.ARCHIVE_ROOT),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
            ) {
                FcText(
                    text = stringResource(R.string.student_archive_heading),
                    modifier = Modifier.semantics { heading() },
                    style = FcTypography.title,
                    color = FcColors.textPrimary,
                )
                FcText(
                    text = stringResource(R.string.student_archive_lead),
                    style = FcTypography.body,
                    color = FcColors.textPrimary,
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(FcSpacing.space2),
                ) {
                    FcText(
                        text = stringResource(R.string.student_archive_bullet_hide),
                        style = FcTypography.body,
                        color = FcColors.textPrimary,
                    )
                    FcText(
                        text = stringResource(R.string.student_archive_bullet_no_new),
                        style = FcTypography.body,
                        color = FcColors.textPrimary,
                    )
                    FcText(
                        text = stringResource(R.string.student_archive_bullet_history),
                        style = FcTypography.body,
                        color = FcColors.textPrimary,
                    )
                    FcText(
                        text = stringResource(R.string.student_archive_bullet_restore),
                        style = FcTypography.body,
                        color = FcColors.textPrimary,
                    )
                }
                FcText(
                    text = stringResource(R.string.student_archive_footer),
                    style = FcTypography.body,
                    color = FcColors.textSecondary,
                )
                errorMessage?.let { message ->
                    FcText(
                        text = message,
                        modifier = Modifier.testTag(StudentTestTags.ARCHIVE_ERROR),
                        style = FcTypography.caption,
                        color = FcColors.statusDestructive,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FcColors.surfacePage)
                    .padding(top = FcSpacing.space2),
                verticalArrangement = Arrangement.spacedBy(FcSpacing.space2),
            ) {
                FcButton(
                    title = stringResource(R.string.student_archive_heading),
                    modifier = Modifier.testTag(StudentTestTags.ARCHIVE_CONFIRM),
                    enabled = !isArchiving,
                    onClick = {
                        scope.launch {
                            if (state.archive()) onArchived()
                        }
                    },
                )
                FcLinkButton(
                    title = stringResource(R.string.common_cancel),
                    modifier = Modifier.testTag(StudentTestTags.ARCHIVE_CANCEL),
                    enabled = !isArchiving,
                    onClick = onCancel,
                )
            }
        }
    }
}

@Composable
fun DeleteStudentScreen(
    viewModel: DeleteStudentViewModel,
    onFinish: (DeleteStudentFinish) -> Unit,
    autoLoad: Boolean = true,
    insets: WindowInsets = WindowInsets.safeDrawing,
) {
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel, autoLoad) {
        if (autoLoad && viewModel.uiState.impact == null && viewModel.uiState.errorMessage == null) {
            viewModel.load()
        }
    }

    val state = viewModel.uiState
    val impact = state.impact

    FcPlatformShell(
        onBack = {
            if (state.didDelete) {
                onFinish(DeleteStudentFinish.Deleted)
            } else {
                onFinish(DeleteStudentFinish.Cancelled)
            }
        },
        insets = insets,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = FcSpacing.space4)
                .testTag(StudentTestTags.DELETE_ROOT),
        ) {
            when {
                state.didDelete -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
                    ) {
                        FcText(
                            text = stringResource(R.string.student_delete_done_title),
                            modifier = Modifier
                                .testTag(StudentTestTags.DELETE_DONE)
                                .semantics { heading() },
                            style = FcTypography.title,
                            color = FcColors.textPrimary,
                        )
                        FcButton(
                            title = stringResource(R.string.student_delete_back_to_list),
                            modifier = Modifier.testTag(StudentTestTags.DELETE_BACK_TO_LIST),
                            onClick = { onFinish(DeleteStudentFinish.Deleted) },
                        )
                    }
                }

                impact != null && impact.hasInProgressSession -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
                    ) {
                        FcText(
                            text = stringResource(R.string.student_delete_blocked_title, impact.displayName),
                            modifier = Modifier
                                .testTag(StudentTestTags.DELETE_BLOCKED)
                                .semantics { heading() },
                            style = FcTypography.title,
                            color = FcColors.textPrimary,
                        )
                        FcText(
                            text = stringResource(R.string.student_delete_blocked_body),
                            style = FcTypography.body,
                            color = FcColors.textSecondary,
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(FcColors.surfacePage)
                            .padding(top = FcSpacing.space2),
                        verticalArrangement = Arrangement.spacedBy(FcSpacing.space2),
                    ) {
                        FcButton(
                            title = stringResource(R.string.common_resume_session),
                            modifier = Modifier.testTag(StudentTestTags.DELETE_CONTINUE_TRAINING),
                            onClick = { onFinish(DeleteStudentFinish.ContinueTraining(impact.inProgressSessionID)) },
                        )
                        FcLinkButton(
                            title = stringResource(R.string.student_delete_back_to_detail),
                            modifier = Modifier.testTag(StudentTestTags.DELETE_BACK_TO_DETAIL),
                            onClick = { onFinish(DeleteStudentFinish.Cancelled) },
                        )
                        FcLinkButton(
                            title = stringResource(R.string.common_cancel),
                            modifier = Modifier.testTag(StudentTestTags.DELETE_CANCEL),
                            onClick = { onFinish(DeleteStudentFinish.Cancelled) },
                        )
                    }
                }

                impact != null -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(FcSpacing.space3),
                    ) {
                        FcText(
                            text = stringResource(R.string.student_delete_title),
                            modifier = Modifier.semantics { heading() },
                            style = FcTypography.title,
                            color = FcColors.textPrimary,
                        )
                        FcText(
                            text = stringResource(R.string.student_delete_lead, impact.displayName),
                            style = FcTypography.body,
                            color = FcColors.textPrimary,
                        )
                        FcText(
                            text = stringResource(R.string.student_delete_also_title),
                            style = FcTypography.headline,
                            color = FcColors.textPrimary,
                        )
                        FcText(
                            text = stringResource(R.string.student_delete_bullet_profile),
                            style = FcTypography.body,
                            color = FcColors.textPrimary,
                        )
                        FcText(
                            text = stringResource(R.string.student_delete_bullet_notes),
                            style = FcTypography.body,
                            color = FcColors.textPrimary,
                        )
                        impact.appointmentCount?.let { count ->
                            FcText(
                                pluralStringResource(R.plurals.student_delete_appointments, count, count),
                                Modifier.testTag("delete-student-appointments"),
                                style = FcTypography.body,
                                color = FcColors.textPrimary,
                            )
                        }
                        impact.completedSessionCount?.let { count ->
                            FcText(
                                text = pluralStringResource(R.plurals.student_delete_completed_sessions, count, count),
                                style = FcTypography.body,
                                color = FcColors.textPrimary,
                            )
                        }
                        FcText(
                            text = stringResource(R.string.student_delete_confirm_prompt),
                            style = FcTypography.body,
                            color = FcColors.textPrimary,
                        )
                        FcTextField(
                            title = stringResource(R.string.student_delete_confirm_field),
                            value = state.typedName,
                            onValueChange = viewModel::updateTypedName,
                            modifier = Modifier.testTag(StudentTestTags.DELETE_NAME),
                            enabled = !state.isDeleting,
                        )
                        (state.errorKind?.let { stringResource(it.resId) } ?: state.errorMessage)?.let { message ->
                            FcText(
                                text = message,
                                modifier = Modifier.testTag(StudentTestTags.DELETE_ERROR),
                                style = FcTypography.caption,
                                color = FcColors.statusDestructive,
                            )
                        }
                        FcText(
                            text = stringResource(R.string.student_delete_footer),
                            style = FcTypography.caption,
                            color = FcColors.textSecondary,
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(FcColors.surfacePage)
                            .padding(top = FcSpacing.space2),
                        verticalArrangement = Arrangement.spacedBy(FcSpacing.space2),
                    ) {
                        FcButton(
                            title = stringResource(R.string.student_delete_title),
                            modifier = Modifier.testTag(StudentTestTags.DELETE_CONFIRM),
                            enabled = state.canConfirmDelete,
                            onClick = {
                                scope.launch { viewModel.confirmDelete() }
                            },
                        )
                        FcLinkButton(
                            title = stringResource(R.string.common_cancel),
                            modifier = Modifier.testTag(StudentTestTags.DELETE_CANCEL),
                            enabled = !state.isDeleting,
                            onClick = { onFinish(DeleteStudentFinish.Cancelled) },
                        )
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
                    ) {
                        (state.errorKind?.let { stringResource(it.resId) } ?: state.errorMessage)?.let { message ->
                            FcText(
                                text = message,
                                modifier = Modifier.testTag(StudentTestTags.DELETE_ERROR),
                                style = FcTypography.caption,
                                color = FcColors.statusDestructive,
                            )
                            FcButton(
                                title = stringResource(R.string.common_retry),
                                modifier = Modifier.testTag(StudentTestTags.DELETE_RETRY),
                                enabled = !state.isLoading,
                                onClick = { scope.launch { viewModel.load() } },
                            )
                        }
                    }
                    FcLinkButton(
                        title = stringResource(R.string.common_cancel),
                        modifier = Modifier.testTag(StudentTestTags.DELETE_CANCEL),
                        onClick = { onFinish(DeleteStudentFinish.Cancelled) },
                    )
                }
            }
        }
    }
}

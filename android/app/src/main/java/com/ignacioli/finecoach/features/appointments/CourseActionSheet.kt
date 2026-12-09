package com.ignacioli.finecoach.features.appointments
import com.ignacioli.finecoach.core.presentation.AppLocale

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.appointment.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.designsystem.*
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

class CourseActionState(val id: UUID, private val appointments: AppointmentUseCases,
    private val credits: CreditUseCases, private val students: StudentUseCases,
    private val clock: AppClock, private val zone: ZoneId) {
    var row by mutableStateOf<Appointment?>(null); private set
    var name by mutableStateOf(""); private set
    var deletable by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    @get:StringRes var errorRes: Int? by mutableStateOf(null); private set
    val error: String? get() = errorRes?.let(::courseErrorFallback)
    var previous by mutableStateOf<SessionID?>(null); private set
    var opened by mutableStateOf<SessionID?>(null); private set
    var changed by mutableStateOf(false); private set
    suspend fun load() {
        errorRes = null; deletable = false
        when (val found = appointments.find(id)) {
            is ApplicationResult.Failure -> { errorRes = R.string.course_error_load; return }
            is ApplicationResult.Success -> row = found.value
        }
        val current = row ?: run { errorRes = R.string.appointment_error_not_found; return }
        when (val found = students.displayNames(setOf(current.studentID))) {
            is ApplicationResult.Failure -> { errorRes = R.string.course_error_load; return }
            is ApplicationResult.Success -> name = found.value[current.studentID].orEmpty()
        }
        when (val ledger = credits.ledger(current.studentID)) {
            is ApplicationResult.Failure -> errorRes = R.string.course_error_ledger
            is ApplicationResult.Success -> deletable = current.canPermanentlyDelete(clock.now(), zone) &&
                ledger.value.none { it.linkedAppointmentID == id.toString() }
        }
    }
    suspend fun start() {
        if (busy) return
        busy = true; errorRes = null
        when (val result = appointments.startTraining(id)) {
            is ApplicationResult.Failure -> errorRes = R.string.course_error_start
            is ApplicationResult.Success -> when (val value = result.value) {
                is AppointmentTrainingStartResult.Started -> opened = value.session.sessionID
                is AppointmentTrainingStartResult.PreviousTrainingNeedsHandling -> previous = value.sessionID
            }
        }
        busy = false
    }
    suspend fun cancel() = mutate { appointments.cancel(id) }
    suspend fun delete() { if (deletable) mutate { appointments.deleteFuture(id, true) } }
    suspend fun absent(choice: AbsentCreditChoice) {
        if (busy) return
        busy = true; errorRes = null
        when (val result = appointments.markAbsent(id, choice, true)) {
            is ApplicationResult.Failure -> errorRes = R.string.course_error_absent
            is ApplicationResult.Success -> {
                row = result.value.appointment
                if (result.value.settlement is ApplicationResult.Failure) errorRes = R.string.course_error_absent_settlement
                else changed = true
            }
        }
        busy = false
    }
    private suspend fun mutate(action: suspend () -> ApplicationResult<*>) {
        if (busy) return
        busy = true; errorRes = null
        when (action()) {
            is ApplicationResult.Failure -> errorRes = R.string.course_error_generic
            is ApplicationResult.Success -> changed = true
        }
        busy = false
    }
}

private fun courseErrorFallback(@StringRes resId: Int): String = when (resId) {
    R.string.course_error_load -> "Couldn't load appointment. Try again."
    R.string.appointment_error_not_found -> "Appointment not found."
    R.string.course_error_ledger -> "Couldn't load credit history. Try again."
    R.string.course_error_start -> "Couldn't start session. Try again."
    R.string.course_error_absent -> "Couldn't mark no-show. Try again."
    R.string.course_error_absent_settlement -> "Marked no-show, but credit deduction failed. Try again."
    else -> "Couldn't complete that. Try again."
}

@Composable
fun CourseActionSheet(state: CourseActionState, onDismiss: () -> Unit, onChanged: () -> Unit,
    onEdit: (UUID) -> Unit, onSession: (SessionID) -> Unit) {
    val scope = rememberCoroutineScope()
    val locale = AppLocale.currentLocale()
    val listSeparator = stringResource(R.string.common_list_separator)
    var confirmation by remember { mutableStateOf<String?>(null) }
    var choosingAbsent by remember { mutableStateOf(false) }
    LaunchedEffect(state) { state.load() }
    LaunchedEffect(state.changed) { if (state.changed) onChanged() }
    LaunchedEffect(state.opened) { state.opened?.let(onSession) }
    val row = state.row
    val sheetTitle = row?.let {
        stringResource(R.string.course_sheet_title_format, it.startTime.hourMinute(), stringResource(R.string.common_duration_minutes, it.durationMinutes))
    } ?: stringResource(R.string.course_sheet_default_title)
    if (confirmation == null) FcBottomSheet(sheetTitle, onDismiss,
        Modifier.testTag("course-sheet"), titleStyle = FcTypography.title, accessory = {
            row?.let {
                val statusRes = when (it.status) {
                    AppointmentStatus.scheduled -> R.string.appointment_status_upcoming
                    AppointmentStatus.inProgress -> R.string.ds_status_in_progress
                    AppointmentStatus.completed -> R.string.appointment_status_completed
                    AppointmentStatus.cancelled -> R.string.appointment_status_cancelled
                    AppointmentStatus.absent -> R.string.appointment_status_absent
                }
                FcText(stringResource(statusRes), style = FcTypography.caption, color = FcColors.textSecondary)
            }
        }, subtitle = row?.let {
            val focus = BodyPart.entries.filter { part -> part in it.trainingFocus }.joinToString(listSeparator) { part -> part.displayName(locale) }
            listOf(state.name, focus).filter(String::isNotBlank).joinToString(" · ")
        }) {
        Column(Modifier.fillMaxWidth().testTag("course-actions")) {
            state.errorRes?.let { FcText(stringResource(it), Modifier.testTag("course-error"), style = FcTypography.caption, color = FcColors.statusDestructive) }
            state.previous?.let { previous ->
                FcText(stringResource(R.string.course_previous_training_hint), style = FcTypography.caption, color = FcColors.textSecondary)
                FcButton(stringResource(R.string.course_open_previous), Modifier.testTag("course-previous"), !state.busy) { onSession(previous) }
            }
            if (row == null) FcButton(stringResource(R.string.common_retry), Modifier.testTag("course-retry")) { scope.launch { state.load() } }
            else if (row.status == AppointmentStatus.scheduled || (row.status == AppointmentStatus.absent && state.errorRes != null)) {
                if (choosingAbsent || row.status == AppointmentStatus.absent) {
                    FcSectionLabel(stringResource(R.string.course_action_mark_absent))
                    if (row.absentCreditChoice != AbsentCreditChoice.charged) FcActionRow(stringResource(R.string.course_absent_no_deduction), Modifier.testTag("course-absent-free"), enabled = !state.busy) { scope.launch { state.absent(AbsentCreditChoice.notCharged) } }
                    FcListRowDivider()
                    if (row.absentCreditChoice != AbsentCreditChoice.notCharged) FcActionRow(stringResource(R.string.course_absent_deduct_credit), Modifier.testTag("course-absent-debit"), enabled = !state.busy) { scope.launch { state.absent(AbsentCreditChoice.charged) } }
                    FcLinkButton(stringResource(R.string.common_back), Modifier.fillMaxWidth().testTag("course-absent-back")) { choosingAbsent = false }
                } else {
                    FcButton(stringResource(R.string.common_start_session), Modifier.padding(vertical = FcSpacing.space2).testTag("course-start"), !state.busy) { scope.launch { state.start() } }
                    FcActionRow(stringResource(R.string.course_action_mark_absent), Modifier.testTag("course-absent"), detail = stringResource(R.string.course_action_mark_absent_detail), enabled = !state.busy) { choosingAbsent = true }
                    FcListRowDivider()
                    FcActionRow(stringResource(R.string.course_action_edit), Modifier.testTag("course-edit"), enabled = !state.busy) { onEdit(state.id) }
                    FcListRowDivider()
                    FcActionRow(stringResource(R.string.course_action_cancel), Modifier.testTag("course-cancel"), detail = stringResource(R.string.course_action_requires_confirm), destructive = true, enabled = !state.busy) { confirmation = "cancel" }
                    if (state.deletable) {
                        FcListRowDivider()
                        FcActionRow(stringResource(R.string.course_action_delete), Modifier.testTag("course-delete"), detail = stringResource(R.string.course_action_requires_confirm), destructive = true, enabled = !state.busy) { confirmation = "delete" }
                    }
                }
            } else if (row.status == AppointmentStatus.inProgress && row.linkedSessionID != null) {
                FcButton(stringResource(R.string.common_resume_session), Modifier.testTag("course-continue")) { onSession(SessionID.fromUUID(row.linkedSessionID)) }
            }
            FcLinkButton(stringResource(R.string.common_cancel), Modifier.fillMaxWidth().testTag("course-dismiss"), enabled = !state.busy, onClick = onDismiss)
        }
    }
    confirmation?.let { action ->
        val isDelete = action == "delete"
        FcConfirmationDialog(
            stringResource(if (isDelete) R.string.course_confirm_delete_title else R.string.course_confirm_cancel_title),
            stringResource(if (isDelete) R.string.course_confirm_delete_message else R.string.course_confirm_cancel_message),
            stringResource(if (isDelete) R.string.course_action_delete else R.string.course_action_cancel),
            { confirmation = null; scope.launch { if (isDelete) state.delete() else state.cancel() } },
            { confirmation = null },
            cancelTitle = stringResource(R.string.common_cancel),
            tag = "course-confirm",
        )
    }
}

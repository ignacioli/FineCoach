package com.ignacioli.finecoach.features.appointments

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.*
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.appointment.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import java.time.*
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

internal sealed interface AppointmentUiMessage {
    data class Resource(@StringRes val resId: Int, val arg: Int? = null) : AppointmentUiMessage
    data class ConflictCount(val count: Int) : AppointmentUiMessage
    data class Preview(val count: Int, val first: LocalDate, val last: LocalDate, val intervalDays: Long) : AppointmentUiMessage
    data class Raw(val value: String) : AppointmentUiMessage
}

/** UI draft only; success is published only after the atomic application operation succeeds. */
class AppointmentEditorState(private val appointments: AppointmentUseCases, private val studentUseCases: StudentUseCases,
    private val clock: AppClock, val zone: ZoneId, initialDate: LocalDate, val appointmentID: UUID? = null) {
    enum class Scope { single, future }
    var students by mutableStateOf<List<StudentRecord>>(emptyList()); private set
    var studentID by mutableStateOf<StudentID?>(null)
    var date by mutableStateOf(initialDate)
    var time by mutableStateOf(LocalTime.of(9, 0))
    var duration by mutableStateOf(60)
    var focus by mutableStateOf<Set<BodyPart>>(emptySet())
    var interval by mutableStateOf<RecurrenceInterval?>(null)
    var endByCount by mutableStateOf(false)
    var endDate by mutableStateOf(initialDate.plusDays(28))
    var count by mutableStateOf(8)
    var reminderEnabled by mutableStateOf(true)
    var lead by mutableStateOf(ReminderLeadMinutes.sixty)
    var loaded by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    var saved by mutableStateOf(false); private set
    private var errorMsg by mutableStateOf<AppointmentUiMessage?>(null)
    internal val errorMessage: AppointmentUiMessage? get() = errorMsg
    val error: String? get() = errorMsg?.resolveEnglish()
    fun error(context: Context): String? = errorMsg?.resolve(context)
    var original by mutableStateOf<Appointment?>(null); private set
    var series by mutableStateOf<RecurrenceSeries?>(null); private set
    var affectedCount by mutableStateOf(0); private set
    var scopeRequested by mutableStateOf(false); private set
    private var conflictMsg by mutableStateOf<AppointmentUiMessage?>(null)
    internal val conflictMessage: AppointmentUiMessage? get() = conflictMsg
    val conflict: String? get() = conflictMsg?.resolveEnglish()
    private var pendingScope: Scope? = null
    val editing get() = appointmentID != null
    val termination get() = if (endByCount) RecurrenceTermination.RepeatCount(count) else RecurrenceTermination.EndDate(endDate)
    internal val boundErrorMessage: AppointmentUiMessage? get() = when {
        endByCount && count < 2 -> AppointmentUiMessage.Resource(R.string.appointment_error_invalid_count)
        !endByCount && endDate < date -> AppointmentUiMessage.Resource(R.string.appointment_error_end_before_start)
        endByCount && count > RecurrenceSeries.MAXIMUM_INSTANCES -> AppointmentUiMessage.Resource(R.string.appointment_error_recurrence_limit, RecurrenceSeries.MAXIMUM_INSTANCES)
        !endByCount && ChronoUnit.DAYS.between(date, endDate) > RecurrenceSeries.MAXIMUM_INSTANCES -> AppointmentUiMessage.Resource(R.string.appointment_error_recurrence_limit, RecurrenceSeries.MAXIMUM_INSTANCES)
        else -> null
    }
    val boundError: String? get() = boundErrorMessage?.resolveEnglish()
    val validBound get() = boundErrorMessage == null
    internal val previewMessage: AppointmentUiMessage? get() {
        val repeat = interval ?: return null
        boundErrorMessage?.let { return it }
        val dates = RecurrenceSeries.materializedDates(repeat, date, termination)
        if (dates.isEmpty()) return null
        return AppointmentUiMessage.Preview(dates.size, dates.first(), dates.last(), repeat.days)
    }
    val preview: String? get() = previewMessage?.resolveEnglish()
    fun preview(context: Context): String? = previewMessage?.resolve(context)
    suspend fun load() {
        when (val result = studentUseCases.list()) {
            is ApplicationResult.Failure -> { errorMsg = AppointmentUiMessage.Resource(R.string.appointment_error_load_students); return }
            is ApplicationResult.Success -> students = result.value.filter { it.lifecycle == StudentLifecycle.active }
        }
        if (!editing) { if (studentID == null) studentID = students.firstOrNull()?.studentID }
        else {
            when (val result = appointments.find(checkNotNull(appointmentID))) {
                is ApplicationResult.Failure -> { errorMsg = AppointmentUiMessage.Resource(R.string.appointment_error_load_appointment); return }
                is ApplicationResult.Success -> {
                    val row = result.value ?: run { errorMsg = AppointmentUiMessage.Resource(R.string.appointment_error_not_found); return }
                    if (row.status != AppointmentStatus.scheduled) { errorMsg = AppointmentUiMessage.Resource(R.string.appointment_error_not_editable); return }
                    original = row; studentID = row.studentID; date = row.date; time = row.startTime
                    duration = row.durationMinutes; focus = row.trainingFocus; reminderEnabled = row.reminderEnabled
                    lead = row.reminderLeadMinutes ?: ReminderLeadMinutes.sixty
                    if (row.seriesID != null && !row.isDetachedException) when (val found = appointments.series(row.seriesID)) {
                        is ApplicationResult.Failure -> { errorMsg = AppointmentUiMessage.Resource(R.string.appointment_error_load_series); return }
                        is ApplicationResult.Success -> series = found.value?.takeIf { it.status == RecurrenceSeriesStatus.active }
                    }
                }
            }
        }
        original?.let { row -> if (series != null) {
            when (val found = appointments.all()) {
                is ApplicationResult.Failure -> { errorMsg = AppointmentUiMessage.Resource(R.string.appointment_error_load_affected); return }
                is ApplicationResult.Success -> affectedCount = found.value.count {
                    it.seriesID == row.seriesID && it.date >= row.date && it.status == AppointmentStatus.scheduled && !it.isDetachedException
                }
            }
        } }
        loaded = true; errorMsg = null

    }
    fun dismissScope() { scopeRequested = false }
    fun dismissConflict() { conflictMsg = null; pendingScope = null }
    suspend fun overrideConflict() { if (conflictMsg == null) return; conflictMsg = null; save(pendingScope, override = true) }
    suspend fun save(scope: Scope? = null, override: Boolean = false) {
        if (busy || !loaded || saved) return
        errorMsg = null
        val id = studentID ?: run { errorMsg = AppointmentUiMessage.Resource(R.string.appointment_error_select_student); return }
        if (duration <= 0) { errorMsg = AppointmentUiMessage.Resource(R.string.appointment_error_invalid_duration); return }
        if (!editing && interval != null && !validBound) { errorMsg = boundErrorMessage; return }
        val old = original
        val scheduleChanged = old != null && (old.date != date || old.startTime != time || old.durationMinutes != duration ||
            old.reminderEnabled != reminderEnabled || (reminderEnabled && old.reminderLeadMinutes != lead))
        if (old != null && !scheduleChanged && old.trainingFocus == focus) { saved = true; return }
        if (scheduleChanged && series != null && scope == null) { scopeRequested = true; return }
        if (scope == Scope.future && old?.date != date) { errorMsg = AppointmentUiMessage.Resource(R.string.appointment_error_date_changed_scope); return }
        scopeRequested = false; pendingScope = scope
        busy = true
        try {
            val now = clock.now()
            val candidate = Appointment(old?.id ?: UUID.randomUUID(), id, date = date, startTime = time,
                durationMinutes = duration, reminderEnabled = reminderEnabled, reminderLeadMinutes = if (reminderEnabled) lead else null,
                trainingFocus = focus, createdAtUTC = old?.createdAtUTC ?: now, updatedAtUTC = now)
            val result: ApplicationResult<*> = when {
                old != null && !scheduleChanged -> appointments.updateTrainingFocus(old.id, focus)
                old != null && scope == Scope.future -> appointments.editFuture(checkNotNull(old.seriesID), old.date,
                    FutureAppointmentEdit(time, duration, reminderEnabled, lead, if (focus != old.trainingFocus) focus else null), override)
                old != null -> appointments.editSingle(old.id, AppointmentEdit(date, time, duration, reminderEnabled, lead,
                    if (focus != old.trainingFocus) focus else null), override)
                interval == null -> appointments.createSingle(candidate, override)
                else -> appointments.createRecurring(RecurrenceSeries(UUID.randomUUID(), id, checkNotNull(interval), termination,
                    time, duration, reminderEnabled, if (reminderEnabled) lead else null, createdAtUTC = now, updatedAtUTC = now), date, focus, override)
            }
            when (result) {
                is ApplicationResult.Success -> saved = true
                is ApplicationResult.Failure -> {
                    if (result.error.code == ApplicationErrorCode.conflict && !override) {
                        when {
                            old != null && scope == Scope.future -> conflictMsg = AppointmentUiMessage.Raw("")
                            old == null && interval != null -> {
                                var conflictingCount = 0
                                for (day in RecurrenceSeries.materializedDates(checkNotNull(interval), date, termination)) {
                                    when (val checked = appointments.conflicts(candidate.copy(date = day))) {
                                        is ApplicationResult.Failure -> { errorMsg = AppointmentUiMessage.Resource(R.string.appointment_error_check_conflicts); return }
                                        is ApplicationResult.Success -> if (checked.value.isNotEmpty()) conflictingCount++
                                    }
                                }
                                conflictMsg = AppointmentUiMessage.ConflictCount(conflictingCount)
                            }
                            else -> when (val checked = appointments.conflicts(candidate, old?.id)) {
                                is ApplicationResult.Failure -> errorMsg = AppointmentUiMessage.Resource(R.string.appointment_error_check_conflicts)
                                is ApplicationResult.Success -> conflictMsg = AppointmentUiMessage.Raw(checked.value.joinToString("\n") {
                                    "${it.displayName} ${it.start.atZone(zone).toLocalTime().hourMinute()}"
                                })
                            }
                        }
                    } else errorMsg = AppointmentUiMessage.Resource(R.string.appointment_error_save)
                }
            }
        } finally { busy = false }
    }
}

private fun AppointmentUiMessage.resolve(context: Context): String {
    val locale = context.resources.configuration.locales.get(0) ?: Locale.getDefault()
    return when (this) {
        is AppointmentUiMessage.Raw -> value
        is AppointmentUiMessage.ConflictCount -> context.resources.getQuantityString(R.plurals.appointment_conflict_count, count, count)
        is AppointmentUiMessage.Preview -> {
            val firstDay = LocaleDateFormatting.monthDay(first, locale)
            val lastDay = LocaleDateFormatting.monthDay(last, locale)
            context.resources.getQuantityString(R.plurals.appointment_recurrence_preview, count, count, firstDay, lastDay, intervalDays)
        }
        is AppointmentUiMessage.Resource -> if (arg != null) context.getString(resId, arg) else context.getString(resId)
    }
}

private fun AppointmentUiMessage.resolveEnglish(): String = when (this) {
    is AppointmentUiMessage.Raw -> value
    is AppointmentUiMessage.ConflictCount ->
        if (count == 1) "1 session has a time conflict." else "$count sessions have a time conflict."
    is AppointmentUiMessage.Preview -> {
        val firstDay = LocaleDateFormatting.monthDay(first, Locale.US)
        val lastDay = LocaleDateFormatting.monthDay(last, Locale.US)
        val word = if (count == 1) "session" else "sessions"
        "Will create $count $word ($firstDay – $lastDay, every $intervalDays days)"
    }
    is AppointmentUiMessage.Resource -> when (resId) {
        R.string.appointment_error_invalid_count -> "Enter a valid number."
        R.string.appointment_error_end_before_start -> "End date cannot be before start date."
        R.string.appointment_error_recurrence_limit -> "Recurring series cannot exceed $arg sessions."
        R.string.appointment_error_load_students -> "Couldn't load students. Try again."
        R.string.appointment_error_load_appointment -> "Couldn't load appointment. Try again."
        R.string.appointment_error_not_found -> "Appointment not found."
        R.string.appointment_error_not_editable -> "This appointment cannot be edited."
        R.string.appointment_error_load_series -> "Couldn't load repeat schedule. Try again."
        R.string.appointment_error_load_affected -> "Couldn't load affected appointments. Try again."
        R.string.appointment_error_select_student -> "Select a student."
        R.string.appointment_error_invalid_duration -> "Duration must be greater than 0."
        R.string.appointment_error_date_changed_scope -> "Date changed. Choose This Session Only."
        R.string.appointment_error_check_conflicts -> "Couldn't check time conflicts. Try again."
        else -> "Couldn't save appointment. Try again."
    }
}

package com.ignacioli.finecoach.features.appointments
import com.ignacioli.finecoach.core.presentation.AppLocale

import androidx.annotation.StringRes
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.appointment.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import java.time.*
import java.util.Locale

class AppointmentListState(val appointments: AppointmentUseCases, private val students: StudentUseCases,
    val clock: AppClock, val zone: ZoneId) {
    var rows by mutableStateOf<List<Appointment>>(emptyList()); private set
    var names by mutableStateOf<Map<StudentID, String>>(emptyMap()); private set
    var loaded by mutableStateOf(false); private set
    var error by mutableStateOf<ApplicationError?>(null); private set
    private var generation = 0L
    private var range: Pair<LocalDate, LocalDate>? = null
    fun invalidate() {
        generation++
        range = null
        rows = emptyList(); names = emptyMap(); loaded = false; error = null
    }
    val today get() = clock.today(zone)
    suspend fun load(first: LocalDate = today, last: LocalDate = first) {
        val requestedRange = first to last
        if (range != requestedRange) invalidate() else { generation++; error = null }
        range = requestedRange
        val request = generation
        val result = appointments.inDateRange(first,last)
        if (request != generation) return
        when (result) {
            is ApplicationResult.Failure -> error = result.error
            is ApplicationResult.Success -> {
                val labels = students.displayNames(result.value.map { it.studentID }.toSet())
                if (request != generation) return
                when (labels) {
                    is ApplicationResult.Failure -> { error = labels.error; return }
                    is ApplicationResult.Success -> {
                        Snapshot.withMutableSnapshot {
                            rows = result.value; names = result.value.associate { it.studentID to labels.value[it.studentID].orEmpty() }
                            loaded = true; error = null
                        }
                    }
                }
            }
        }
    }
    @Composable
    fun title(row: Appointment): String {
        val locale = AppLocale.currentLocale()
        val separator = stringResource(R.string.common_list_separator)
        return title(row, locale, separator)
    }

    fun title(row: Appointment, locale: Locale = Locale.getDefault(), separator: String = ", ") =
        listOfNotNull(names[row.studentID], focus(row, locale, separator).takeIf { it.isNotBlank() }).joinToString(" · ")

    fun focus(row: Appointment, locale: Locale = Locale.getDefault(), separator: String = ", "): String =
        BodyPart.entries.filter { it in row.trainingFocus }.joinToString(separator) { it.displayName(locale) }

    @StringRes
    fun statusRes(row: Appointment, overdue: Boolean = false): Int = when (row.status) {
        AppointmentStatus.scheduled -> if (overdue) R.string.appointment_status_overdue else R.string.appointment_status_upcoming
        AppointmentStatus.inProgress -> R.string.appointment_status_in_progress
        AppointmentStatus.completed -> R.string.appointment_status_completed
        AppointmentStatus.cancelled -> R.string.appointment_status_cancelled
        AppointmentStatus.absent -> R.string.appointment_status_absent
    }

    @Composable
    fun status(row: Appointment, overdue: Boolean = false): String = stringResource(statusRes(row, overdue))
}

internal fun LocalTime.hourMinute(): String = LocaleDateFormatting.hourMinute(this)

package com.ignacioli.finecoach.core.systementry

import com.ignacioli.finecoach.core.domain.appointment.Appointment
import com.ignacioli.finecoach.core.domain.appointment.AppointmentStatus
import com.ignacioli.finecoach.core.domain.common.StudentID
import java.time.*

/** Ephemeral allowlisted widget input. Never serialized or used as a persistence snapshot. */
data class WidgetTodayProjection(
    val localDate: LocalDate,
    val generatedAtUTC: Instant,
    val entries: List<Entry>,
    val finishedCount: Int,
) {
    data class Entry(val startAtUTC: Instant, val studentDisplayName: String, val appointmentID: String)
    enum class DisplayState { placeholder, noClasses, allFinished, classes }
    fun displayState(now: Instant, zone: ZoneId): DisplayState = when {
        localDate != now.atZone(zone).toLocalDate() -> DisplayState.placeholder
        entries.isNotEmpty() -> DisplayState.classes
        finishedCount > 0 -> DisplayState.allFinished
        else -> DisplayState.noClasses
    }
    fun remainingCount(now: Instant, zone: ZoneId) = if (displayState(now, zone) == DisplayState.classes) entries.size else 0
    fun nextEntry(now: Instant, zone: ZoneId): Entry? = if (displayState(now, zone) == DisplayState.classes)
        entries.firstOrNull { it.startAtUTC >= now } ?: entries.firstOrNull() else null
    fun mediumEntries(now: Instant, zone: ZoneId) = if (displayState(now, zone) == DisplayState.classes) entries.take(3) else emptyList()
    companion object {
        fun build(appointments: List<Appointment>, studentDisplayName: (StudentID) -> String, now: Instant, zone: ZoneId): WidgetTodayProjection {
            val today = now.atZone(zone).toLocalDate()
            val rows = appointments.filter { it.date == today }
            return WidgetTodayProjection(today, now, rows.filter { it.status == AppointmentStatus.scheduled || it.status == AppointmentStatus.inProgress }
                .sortedWith(compareBy<Appointment> { it.startInstant(zone) }.thenBy { it.id.toString() })
                .map { Entry(it.startInstant(zone), studentDisplayName(it.studentID), it.id.toString()) },
                rows.count { it.status == AppointmentStatus.completed || it.status == AppointmentStatus.absent })
        }
        fun timelineDates(snapshot: WidgetTodayProjection?, now: Instant, zone: ZoneId): List<Instant> {
            val midnight = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
            val starts = if (snapshot?.displayState(now, zone) == DisplayState.classes)
                snapshot.entries.flatMap { listOf(it.startAtUTC, it.startAtUTC.plusSeconds(1)) }.filter { it > now && it < midnight } else emptyList()
            return (listOf(now, midnight) + starts).distinct().sorted()
        }
    }
}

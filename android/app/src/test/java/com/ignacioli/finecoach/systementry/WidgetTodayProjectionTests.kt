// fictional-data: widget projection fixtures contain invented identity and sensitive canaries.
package com.ignacioli.finecoach.systementry

import com.ignacioli.finecoach.core.systementry.WidgetTodayProjection
import com.ignacioli.finecoach.core.domain.appointment.*
import com.ignacioli.finecoach.core.domain.common.StudentID
import java.time.*
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class WidgetTodayProjectionTests {
    private val now = Instant.parse("2026-12-05T07:00:00Z")
    private val zone = ZoneId.of("Asia/Shanghai")
    private fun row(n: Int, status: AppointmentStatus = AppointmentStatus.scheduled) = Appointment(
        UUID(0, n.toLong()), StudentID.fromUUID(UUID(0, 99)), date = LocalDate.parse("2026-12-05"),
        startTime = LocalTime.of(15, n), status = status, cancellationReason = "虚构取消原因-canary",
        createdAtUTC = now, updatedAtUTC = now)
    @Test fun orderingBoundaryAndMaximumThreeRows() {
        val p = WidgetTodayProjection.build((0..3).reversed().map { row(it) }, { "虚构学员" }, now, zone)
        assertEquals(4, p.remainingCount(now, zone))
        assertEquals(row(0).id.toString(), p.nextEntry(now, zone)?.appointmentID)
        assertEquals(row(1).id.toString(), p.nextEntry(now.plusSeconds(1), zone)?.appointmentID)
        assertEquals(3, p.mediumEntries(now, zone).size)
        assertEquals(row(0).id.toString(), p.nextEntry(now.plusSeconds(3600), zone)?.appointmentID)
    }
    @Test fun statesAndStaleDateNeverReturnData() {
        val empty = WidgetTodayProjection.build(emptyList(), { error("unused") }, now, zone)
        assertEquals(WidgetTodayProjection.DisplayState.noClasses, empty.displayState(now, zone))
        val done = WidgetTodayProjection.build(listOf(row(0, AppointmentStatus.completed), row(1, AppointmentStatus.absent), row(2, AppointmentStatus.cancelled)), { "unused" }, now, zone)
        assertEquals(2, done.finishedCount)
        assertEquals(WidgetTodayProjection.DisplayState.allFinished, done.displayState(now, zone))
        val tomorrow = Instant.parse("2026-12-05T16:00:00Z")
        assertEquals(WidgetTodayProjection.DisplayState.placeholder, done.displayState(tomorrow, zone))
        assertNull(done.nextEntry(tomorrow, zone)); assertTrue(done.mediumEntries(tomorrow, zone).isEmpty())
    }
    @Test fun timelineUsesLocalMidnightIncludingDstAndExactStartPlusOneSecond() {
        val p = WidgetTodayProjection.build(listOf(row(0)), { "虚构学员" }, now, zone)
        assertEquals(listOf(now, now.plusSeconds(1), Instant.parse("2026-12-05T16:00:00Z")), WidgetTodayProjection.timelineDates(p, now, zone))
        val dst = Instant.parse("2026-03-08T05:00:00Z")
        assertEquals(Instant.parse("2026-03-09T04:00:00Z"), WidgetTodayProjection.timelineDates(null, dst, ZoneId.of("America/New_York")).last())
    }
    @Test fun allowlistedTypesCannotCarrySensitiveFixtureFields() {
        val sensitive = mapOf("sex" to "虚构性别", "packageName" to "虚构课包", "balance" to "999.75", "expiry" to "2099-12-31",
            "body" to "987.654", "injury" to "虚构伤病", "note" to "虚构备注", "setValues" to "888.123", "insight" to "虚构洞察", "cancellationReason" to "虚构取消原因-canary")
        val student = com.ignacioli.finecoach.core.domain.student.StudentDraft("虚构学员",
            com.ignacioli.finecoach.core.domain.common.StudentSex.female, "虚构洞察", "虚构伤病", "虚构备注")
            .makeStudent(StudentID.fromUUID(UUID(0, 99)), now)
        val p = WidgetTodayProjection.build(listOf(row(0)), { student.displayName.value }, now, zone)
        assertEquals(setOf("localDate", "generatedAtUTC", "entries", "finishedCount"), WidgetTodayProjection::class.java.declaredFields.filterNot { java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.toSet())
        assertEquals(setOf("startAtUTC", "studentDisplayName", "appointmentID"), WidgetTodayProjection.Entry::class.java.declaredFields.filterNot { java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.toSet())
        sensitive.values.forEach { assertFalse(p.toString().contains(it)) }
    }
}

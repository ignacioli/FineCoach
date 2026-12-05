// fictional-data: isolated Room students, schedules, and alarm times are invented.
package com.ignacioli.finecoach.widget

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.*
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.appointment.*
import com.ignacioli.finecoach.core.domain.student.StudentDraft
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.systementry.WidgetTodayProjection
import com.ignacioli.finecoach.notifications.ReminderRescheduleReceiver
import java.io.File
import java.time.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TodayWidgetRefresherTests {
    private fun appointmentEvent(event: String) = s2Run {
        var refreshes = 0
        val useCases = AppointmentUseCases(repository, widgets = WidgetRefreshPort { refreshes++ })
        val a = row(student())
        useCases.createSingle(a).requireSuccess(); assertEquals(1, refreshes)
        if (event == "create") return@s2Run
        when (event) {
            "edit" -> useCases.editSingle(a.id, AppointmentEdit(startTime = LocalTime.of(10, 0))).requireSuccess()
            "cancel" -> useCases.cancel(a.id).requireSuccess()
            "delete" -> useCases.deleteFuture(a.id, true).requireSuccess()
            "absent" -> useCases.markAbsent(a.id, AbsentCreditChoice.notCharged, true).requireSuccess()
            "start" -> useCases.startTraining(a.id).requireSuccess()
            else -> error("unknown fixture")
        }
        assertEquals(2, refreshes)
    }
    @Test fun appointmentCreateRefreshes() = appointmentEvent("create")
    @Test fun appointmentEditRefreshes() = appointmentEvent("edit")
    @Test fun appointmentCancelRefreshes() = appointmentEvent("cancel")
    @Test fun appointmentDeleteRefreshes() = appointmentEvent("delete")
    @Test fun appointmentAbsentRefreshes() = appointmentEvent("absent")
    @Test fun appointmentTrainingStartRefreshes() = appointmentEvent("start")
    @Test fun failedMutationDoesNotRefresh() = s2Run {
        var refreshes = 0
        val useCases = AppointmentUseCases(repository, widgets = WidgetRefreshPort { refreshes++ })
        assertTrue(useCases.deleteFuture(java.util.UUID.randomUUID(), true) is ApplicationResult.Failure)
        assertEquals(0, refreshes)
    }
    private fun studentEvent(event: String) = s2Run {
        val id = student(); var refreshes = 0
        val useCases = StudentUseCases(graph.studentRepository, clock, ids, widgets = WidgetRefreshPort { refreshes++ })
        when (event) {
            "rename" -> useCases.update(id, StudentDraft("虚构改名", StudentSex.female)).requireSuccess()
            "archive" -> useCases.archive(id).requireSuccess()
            "delete" -> useCases.delete(id, "虚构排课").requireSuccess()
        }
        assertEquals(1, refreshes)
    }
    @Test fun studentRenameRefreshes() = studentEvent("rename")
    @Test fun studentArchiveRefreshes() = studentEvent("archive")
    @Test fun studentDeleteRefreshes() = studentEvent("delete")
    @Test fun adhocStartAndCompletionRefreshAfterDurableWrites() {
        val f = T009Fixture()
        try { f.test {
            var refreshes = 0
            val active = ActiveSessionUseCases(f.sessions, f.clock, f.ids, WidgetRefreshPort { refreshes++ })
            f.ok(active.startOrOpen(f.studentID)); assertEquals(1, refreshes)
            val content = f.content()
            val finisher = FinishSessionUseCases(f.sessions, active, f.credits, f.history, f.clock, f.zone)
            f.ok(finisher.finish(content.session.sessionID, content.session.revision))
            assertEquals(2, refreshes)
            assertEquals(SessionState.completed, f.ok(f.sessions.find(content.session.sessionID))!!.state)
        } } finally { f.close() }
    }
    @Test fun abandonedEmptySessionRefreshes() {
        val f = T009Fixture()
        try { f.test {
            val session = f.ok(f.active.startOrOpen(f.studentID)); var refreshes = 0
            val finisher = FinishSessionUseCases(f.sessions, f.active, f.credits, f.history, f.clock, f.zone, WidgetRefreshPort { refreshes++ })
            f.ok(finisher.abandonEmpty(session.sessionID, session.revision, true)); assertEquals(1, refreshes)
        } } finally { f.close() }
    }
    @Test fun startsAndMidnightReplanWithoutExactAlarm() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val zone = ZoneId.of("Asia/Shanghai"); var now = Instant.parse("2026-12-05T06:59:59Z")
        val p = WidgetTodayProjection(now.atZone(zone).toLocalDate(), now, listOf(WidgetTodayProjection.Entry(now.plusSeconds(1), "虚构学员", "opaque")), 0)
        val alarms = mutableListOf<Instant>(); var updates = 0
        val refresher = TodayWidgetRefresher(context, enabled = { true }, now = { now }, zone = { zone }, read = { _, _ -> p }, update = { updates++ }, schedule = alarms::add)
        refresher.refresh(); assertEquals(now.plusSeconds(1), alarms.last())
        now = now.plusSeconds(1); refresher.refresh(); assertEquals(now.plusSeconds(1), alarms.last())
        now = now.plusSeconds(1); refresher.refresh(); assertEquals(Instant.parse("2026-12-05T16:00:00Z"), alarms.last())
        now = alarms.last(); refresher.refresh(); assertEquals(Instant.parse("2026-12-06T16:00:00Z"), alarms.last())
        assertEquals(4, updates)
        val source = mainSource("widget/TodayWidgetRefresher.kt")
        assertTrue(source.contains("manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP")); assertFalse(source.contains("setExact"))
    }
    @Test fun bootTimeAndTimezoneBroadcastsUseSameRefreshPath() = runBlocking {
        var calls = 0
        val receiver = ReminderRescheduleReceiver()
        val port = WidgetRefreshPort { calls++ }
        for (action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) {
            assertTrue(action in ReminderRescheduleReceiver.ACTIONS)
            val before = calls; receiver.refreshWidgetEvent(action, port); assertEquals(action, before + 1, calls)
        }
        receiver.refreshWidgetEvent("fictional.untrusted", port); assertEquals(3, calls)
    }
    @Test fun timezoneChangeUsesFreshZoneAndNextLocalMidnight() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>(); val now = Instant.parse("2026-12-05T07:00:00Z")
        var zone = ZoneId.of("Asia/Shanghai"); val alarms = mutableListOf<Instant>()
        val refresher = TodayWidgetRefresher(context, enabled = { true }, now = { now }, zone = { zone }, read = { _, _ -> null }, update = {}, schedule = alarms::add)
        refresher.refresh(); assertEquals(Instant.parse("2026-12-05T16:00:00Z"), alarms.last())
        zone = ZoneId.of("UTC"); refresher.refresh(); assertEquals(Instant.parse("2026-12-06T00:00:00Z"), alarms.last())
    }
    @Test fun coldStartupReadsRoomAfterProcessGraphReset() = s2Run {
        val id = student(); val a = row(id, clock.today(zone).toString()); cases.createSingle(a).requireSuccess()
        S1Runtime.resetForTest()
        try {
            val p = TodayWidgetData.read(context, clock.now(), zone)
            assertNotNull(p); assertEquals(a.id.toString(), p!!.entries.single().appointmentID)
            assertTrue(mainSource("S1App.kt").contains("TodayWidgetRefresher(context).refresh()"))
        } finally { (S1Runtime.open(context) as? ApplicationResult.Success)?.value?.database?.close(); S1Runtime.resetForTest() }
    }
    @Test fun firstWidgetAdditionRequestsRefreshAndSchedules() {
        val source = mainSource("widget/TodayWidgetReceiver.kt")
        assertTrue(source.contains("override fun onUpdate")); assertTrue(source.contains("TodayWidgetRefreshReceiver.ACTION"))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pending = org.robolectric.Shadows.shadowOf(TodayWidgetRefresher.alarmIntent(context)).savedIntent
        assertEquals(TodayWidgetRefreshReceiver.ACTION, pending.action)
        assertEquals(TodayWidgetRefreshReceiver::class.java.name, pending.component!!.className)
        assertNull(pending.extras)
    }
    private fun mainSource(path: String) = File(System.getProperty("finecoach.storageProjectDirectory"), "src/main/java/com/ignacioli/finecoach/$path").readText()
}

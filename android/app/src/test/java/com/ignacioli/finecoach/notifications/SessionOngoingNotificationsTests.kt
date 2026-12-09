// fictional-data: invented stable IDs, exercises and privacy canaries only.
package com.ignacioli.finecoach.notifications

import android.Manifest
import android.app.*
import android.content.*
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.*
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.systementry.SessionActivityProjection
import com.ignacioli.finecoach.navigation.SystemEntryRoute
import java.time.Instant
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], qualifiers = "zh-rCN")
class SessionOngoingNotificationsTests {
    private var previousLocale: Locale? = null

    @Before fun lockChineseLocale() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.SIMPLIFIED_CHINESE)
    }

    @After fun restoreLocale() {
        previousLocale?.let(Locale::setDefault)
    }
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val id = SessionID.parse("abcde000-0000-4000-8000-000000000001")
    private val other = SessionID.parse("abcde000-0000-4000-8000-000000000002")
    private val now = Instant.parse("2026-12-05T08:00:00Z")
    private val content = SessionActivityProjection("虚构深蹲", 2, null)
    @Test fun templateChannelFourStatesAndPrivatePublicVersion() {
        val n = SessionOngoingNotifications(context)
        assertEquals(NotificationManager.IMPORTANCE_LOW, manager.getNotificationChannel(SessionOngoingNotifications.CHANNEL).importance)
        for (p in listOf(content.copy(completedSetCount = 0), content, content.copy(restEndsAt = now.plusSeconds(120)), content.copy(restEndsAt = now))) {
            val built = n.build(id, p, now)
            assertTrue(built.flags and Notification.FLAG_LOCAL_ONLY != 0)
            assertTrue(built.publicVersion.flags and Notification.FLAG_LOCAL_ONLY != 0)
            assertEquals(R.drawable.ic_ms_timer, built.smallIcon.resId)
            assertEquals(Notification.VISIBILITY_PRIVATE, built.visibility)
            assertTrue(built.flags and Notification.FLAG_ONGOING_EVENT != 0)
            assertTrue(built.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
            assertFalse(built.extras.getBoolean(Notification.EXTRA_COLORIZED))
            assertNull(built.contentView); assertNull(built.bigContentView)
            assertEquals(p.title, built.extras.getString(Notification.EXTRA_TITLE))
            assertEquals(p.secondaryText(now), built.extras.getString(Notification.EXTRA_TEXT))
            assertEquals("训练中", built.publicVersion.extras.getString(Notification.EXTRA_TITLE))
            assertNull(built.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT))
            assertFalse(built.publicVersion.extras.toString().contains("虚构深蹲"))
            assertNotNull(built.contentIntent); assertNotNull(built.deleteIntent)
            assertEquals(p.restEndsAt != null, built.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
            if (p.restEndsAt != null) {
                assertEquals(p.restEndsAt.toEpochMilli(), built.`when`)
                assertEquals(!p.isOverdue(now), built.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
                assertEquals(built.`when`, built.publicVersion.`when`)
            }
        }
    }
    @Test @Config(sdk = [36], qualifiers = "zh-rCN") fun api36RequestsPromotionWithApprovedExtraAndShortCriticalText() {
        val n = SessionOngoingNotifications(context)
        assertTrue(n.build(id, content, now).extras.getBoolean(SessionOngoingNotifications.REQUEST_PROMOTED))
        // Actual promotability is asserted by SessionOngoingPromotabilityInstrumentedTests.
        // This cached Android 16 SDK requires colorization, unlike the approved Phase 2 device.
        assertEquals("2 组", n.build(id, content, now).shortCriticalText)
        assertEquals("已超时", n.build(id, content.copy(restEndsAt = now), now).shortCriticalText)
        assertNull(n.build(id, content.copy(restEndsAt = now.plusSeconds(60)), now).shortCriticalText)
        assertNull(n.build(id, content.copy(completedSetCount = 0), now).shortCriticalText)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS, n.promotionSettingsIntent()!!.action)
        assertEquals(context.packageName, n.promotionSettingsIntent()!!.getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }
    @Test @Config(sdk = [35], qualifiers = "zh-rCN") fun olderSystemsDoNotRequestPromotionOrUsePromotionSettings() {
        val n = SessionOngoingNotifications(context)
        assertFalse(n.build(id, content, now).extras.containsKey(SessionOngoingNotifications.REQUEST_PROMOTED))
        assertNull(n.promotionSettingsIntent())
    }
    @Test fun eachSessionHasOneItemAndDismissalSurvivesAdapterRecreationUntilEnd() {
        val n = SessionOngoingNotifications(context)
        n.publish(id, content, now); n.publish(other, content, now); n.publish(id, content.copy(completedSetCount = 3), now)
        assertEquals(2, manager.activeNotifications.size)
        val delete = shadowOf(manager.activeNotifications.first { it.tag == id.value }.notification.deleteIntent).savedIntent
        assertEquals(setOf(SystemEntryRoute.SESSION), delete.extras!!.keySet())
        SessionOngoingDeleteReceiver().onReceive(context, delete)
        SessionOngoingNotifications(context).publish(id, content, now)
        assertEquals(listOf(other.value), manager.activeNotifications.map { it.tag })
        assertEquals(setOf(id.value), context.getSharedPreferences("dismissed-session-activities", Context.MODE_PRIVATE).all.keys)
        n.end(id); n.publish(id, content, now)
        assertEquals(2, manager.activeNotifications.size)
    }
    @Test fun startupCleanupRemovesOnlyStaleOngoingItemsAndDismissalIDs() {
        val n = SessionOngoingNotifications(context)
        n.publish(id, content, now); n.publish(other, content, now)
        n.dismiss(n.deleteIntent(other))
        manager.notify("unrelated", 77, Notification.Builder(context, RestNotifications.CHANNEL).setSmallIcon(R.drawable.ic_ms_timer).build())
        n.cleanup(setOf(id))
        assertEquals(setOf(id.value, "unrelated"), manager.activeNotifications.map { it.tag }.toSet())
        assertTrue(context.getSharedPreferences("dismissed-session-activities", Context.MODE_PRIVATE).all.isEmpty())
        n.cleanup(emptySet())
        assertEquals(listOf("unrelated"), manager.activeNotifications.map { it.tag })
    }
    @Test @Config(sdk = [33], qualifiers = "zh-rCN") fun deniedNotificationsDoNotBlockCallerOrPost() {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val n = SessionOngoingNotifications(context)
        assertFalse(n.enabled()); n.publish(id, content, now)
        assertTrue(manager.activeNotifications.isEmpty())
    }
    @Test fun disabledChannelDoesNotPost() {
        val n = SessionOngoingNotifications(context)
        manager.createNotificationChannel(NotificationChannel(SessionOngoingNotifications.CHANNEL, "训练进行中", NotificationManager.IMPORTANCE_NONE))
        assertFalse(n.enabled()); n.publish(id, content, now)
        assertTrue(manager.activeNotifications.isEmpty())
    }
    @Test fun invalidDeleteExtrasAreIgnored() {
        val n = SessionOngoingNotifications(context)
        n.publish(id, content, now)
        n.dismiss(n.deleteIntent(id).putExtra("unexpected", "fictional"))
        n.dismiss(n.deleteIntent(id).putExtra(SystemEntryRoute.SESSION, "malformed"))
        assertEquals(1, manager.activeNotifications.size)
    }
    @Test fun committedSessionLifecycleFeedsNotificationAndAbandonRemovesIt() {
        val f = T008Fixture()
        try { f.test {
            f.student(1); f.student(2)
            val graph = S1AppGraph(f.db, f.clock, f.ids, f.generation, context)
            val a = (graph.active.startOrOpen(f.studentID(1), setOf(BodyPart.chest)) as ApplicationResult.Success).value
            val b = (graph.active.startOrOpen(f.studentID(2), setOf(BodyPart.chest)) as ApplicationResult.Success).value
            val coordinator = SessionOngoingCoordinator(graph.sessions, graph.rests, SessionOngoingNotifications(context), f.clock)
            f.db.openHelper.writableDatabase.execSQL("UPDATE students SET displayName='虚构姓名金丝雀', sex='male', injuryNotes='虚构伤病金丝雀', privateCoachNote='虚构备注金丝雀'")
            f.db.openHelper.writableDatabase.execSQL("UPDATE sessions SET privateCoachNote='虚构训练备注金丝雀', studentFacingSummary='虚构总结金丝雀'")
            coordinator.reconcile()
            assertEquals(setOf(a.sessionID.value, b.sessionID.value), manager.activeNotifications.map { it.tag }.toSet())
            manager.activeNotifications.forEach { item ->
                val extras = item.notification.extras.toString() + item.notification.publicVersion.extras.toString()
                listOf("虚构姓名金丝雀", "虚构伤病金丝雀", "虚构备注金丝雀", "虚构训练备注金丝雀", "虚构总结金丝雀").forEach {
                    assertFalse(extras.contains(it))
                }
            }

            coordinator.reconcile(InstallState.VIEWER)
            assertTrue(manager.activeNotifications.isEmpty())
            coordinator.reconcile(InstallState.UNSELECTED)
            assertTrue(manager.activeNotifications.isEmpty())
            coordinator.reconcile()
            assertTrue(graph.finisher.abandonEmpty(a.sessionID, a.revision, true) is ApplicationResult.Success)
            coordinator.reconcile()
            assertEquals(listOf(b.sessionID.value), manager.activeNotifications.map { it.tag })
        } } finally { f.close() }
    }
    private fun withRestSessions(block: suspend (T008Fixture, S1AppGraph, SessionID, SessionID) -> Unit) {
        val f = T008Fixture()
        try { f.test {
            f.time = Instant.ofEpochMilli(System.currentTimeMillis())
            f.student(1); f.student(2)
            val graph = S1AppGraph(f.db, f.clock, f.ids, f.generation, context)
            val a = f.ok(graph.active.startOrOpen(f.studentID(1), setOf(BodyPart.chest))).sessionID
            val b = f.ok(graph.active.startOrOpen(f.studentID(2), setOf(BodyPart.chest))).sessionID
            block(f, graph, a, b)
        } } finally { f.close() }
    }
    private fun freshRests(f: T008Fixture) = com.ignacioli.finecoach.features.session.RestTimerStore(f.clock, RestNotifications(context))
    private suspend fun reconcile(f: T008Fixture, graph: S1AppGraph, rests: com.ignacioli.finecoach.features.session.RestTimerStore = freshRests(f)) {
        SessionOngoingCoordinator(graph.sessions, rests, SessionOngoingNotifications(context), f.clock).reconcile()
    }
    private fun rendered(id: SessionID): Notification = manager.activeNotifications.single {
        it.tag == id.value && it.id == SessionOngoingNotifications.ID
    }.notification
    private fun alarmFor(id: SessionID): Intent = shadowOf(shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.single {
        shadowOf(it.operation).savedIntent.getStringExtra(com.ignacioli.finecoach.navigation.RestNotificationRoute.SESSION) == id.value
    }.operation).savedIntent
    private fun assertTimer(id: SessionID, end: Instant, overdue: Boolean) {
        val n = rendered(id)
        assertEquals(end.toEpochMilli(), n.`when`)
        assertEquals(end.toEpochMilli(), n.extras.getLong("activityRestEnd", -1))
        assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals(!overdue, n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(if (overdue) "已超时" else null, n.extras.getString(Notification.EXTRA_SUB_TEXT))
        assertEquals(n.`when`, n.publicVersion.`when`)
        assertEquals(!overdue, n.publicVersion.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals("训练中", n.publicVersion.extras.getString(Notification.EXTRA_TITLE))
    }
    private fun assertNoTimer(id: SessionID) {
        val n = rendered(id)
        assertFalse(n.extras.containsKey("activityRestEnd"))
        assertFalse(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertNull(n.extras.getString(Notification.EXTRA_SUB_TEXT))
    }
    @Test fun restartKeepsFutureDeadlineAndAlarmTransition() = withRestSessions { f, graph, a, _ ->
        graph.rests.notifications = RestNotifications(context)
        graph.rests.start(a, "虚构深蹲")
        val end = graph.rests.end(a)!!
        val alarm = alarmFor(a)
        reconcile(f, graph, graph.rests)
        assertTimer(a, end, false)
        assertNull(freshRests(f).end(a))
        reconcile(f, graph)
        assertTimer(a, end, false)
        f.time = end.plusSeconds(3)
        RestNotifications(context).receive(alarm, f.time)
        assertTimer(a, end, true)
        // Expired in-process rescheduling cancels only the alert token, not the ongoing timer.
        graph.rests.rescheduleAll()
        assertTimer(a, end, true)
    }
    @Test fun restartWithPastPersistedDeadlineShowsOverdue() = withRestSessions { f, graph, a, _ ->
        val end = f.time.minusSeconds(17)
        assertTrue(context.getSharedPreferences("rest-notification-deadlines", Context.MODE_PRIVATE).edit().putLong(a.value, end.toEpochMilli()).commit())
        reconcile(f, graph)
        assertTimer(a, end, true)
        assertEquals(end, RestNotifications(context).pendingDeadline(a))
    }
    @Test fun restartWithoutRestDoesNotInventTimer() = withRestSessions { f, graph, a, b ->
        assertNull(RestNotifications(context).pendingDeadline(a))
        reconcile(f, graph)
        assertNoTimer(a); assertNoTimer(b)
        reconcile(f, graph)
        assertNoTimer(a)
    }
    @Test fun clearedRestAndEndedSessionCannotReviveOnRestart() = withRestSessions { f, graph, a, b ->
        val end = f.time.plusSeconds(120)
        val adapter = RestNotifications(context)
        adapter.replace(a, end, "虚构深蹲")
        reconcile(f, graph)
        assertTimer(a, end, false)
        val restarted = freshRests(f)
        restarted.clear(a)
        assertNull(adapter.pendingDeadline(a))
        assertNoTimer(a) // Clear synchronously invalidates END before the next reconciliation.
        reconcile(f, graph)
        assertNoTimer(a)
        adapter.replace(b, end, "虚构推举")
        reconcile(f, graph)
        restarted.clear(b)
        val current = f.ok(graph.sessions.find(b))!!
        f.ok(graph.finisher.abandonEmpty(b, current.revision, true))
        reconcile(f, graph)
        assertNull(adapter.pendingDeadline(b))
        assertFalse(manager.activeNotifications.any { it.tag == b.value && it.id == SessionOngoingNotifications.ID })
        reconcile(f, graph)
        assertNoTimer(a)
        assertFalse(manager.activeNotifications.any { it.tag == b.value })
    }
    @Test fun restartRestDeadlinesStayIsolatedPerSession() = withRestSessions { f, graph, a, b ->
        val first = f.time.plusSeconds(120)
        val second = f.time.plusSeconds(180)
        val adapter = RestNotifications(context)
        adapter.replace(a, first, "虚构深蹲"); adapter.replace(b, second, "虚构推举")
        val alarm = alarmFor(a)
        reconcile(f, graph)
        assertTimer(a, first, false); assertTimer(b, second, false)
        f.time = first.plusSeconds(1)
        adapter.receive(alarm, f.time)
        reconcile(f, graph)
        assertTimer(a, first, true); assertTimer(b, second, false)
        freshRests(f).clear(a)
        reconcile(f, graph)
        assertNoTimer(a); assertTimer(b, second, false)
        assertEquals(second, adapter.pendingDeadline(b))
    }
    @Test fun restartAfterDeliveredAlarmPreservesOverdueUntilExplicitClear() = withRestSessions { f, graph, a, _ ->
        val end = f.time.plusSeconds(120)
        val adapter = RestNotifications(context)
        adapter.replace(a, end, "虚构深蹲")
        val alarm = alarmFor(a)
        reconcile(f, graph)
        f.time = end.plusSeconds(5)
        adapter.receive(alarm, f.time)
        assertNull(adapter.pendingDeadline(a))
        reconcile(f, graph)
        assertTimer(a, end, true)
        freshRests(f).clear(a)
        assertNoTimer(a)
        reconcile(f, graph)
        assertNoTimer(a)
    }
}

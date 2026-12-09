// fictional-data: invented stable Session IDs; no people or training values.
package com.ignacioli.finecoach

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.domain.common.SessionID
import com.ignacioli.finecoach.notifications.*
import com.ignacioli.finecoach.navigation.RestNotificationRoute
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
@Config(sdk = [32], qualifiers = "zh-rCN")
class RestNotificationTests {
    private var previousLocale: Locale? = null

    @Before fun lockChineseLocale() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.SIMPLIFIED_CHINESE)
    }

    @After fun restoreLocale() {
        previousLocale?.let(Locale::setDefault)
    }
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val a = SessionID.parse("abcdef00-0000-4000-8000-000000000001")
    private val b = SessionID.parse("abcdef00-0000-4000-8000-000000000002")
    @Test fun routeRejectsMissingExtraKeysDataAndInvalidIdentifiers() {
        val valid = RestNotifications(context).clickIntent(a)
        assertEquals(a, RestNotificationRoute.parse(valid))
        for (intent in listOf(Intent(valid).putExtra("unexpected", "opaque"),
            Intent(valid).apply { removeExtra(RestNotificationRoute.SESSION) },
            Intent(valid).setData(android.net.Uri.parse("content://invalid")),
            Intent(valid).putExtra(RestNotificationRoute.SESSION, "invalid"),
            Intent(valid).putExtra(RestNotificationRoute.SESSION, 1))) {
            assertNull(RestNotificationRoute.parse(intent))
        }
    }
    @Test fun replaceCancelAndProcessAdapterRecreationPreserveSessionIsolation() {
        val adapter = RestNotifications(context)
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        val now = Instant.now()
        adapter.replace(a, now.plusSeconds(120)); adapter.replace(b, now.plusSeconds(120))
        assertEquals(2, alarms.scheduledAlarms.size)
        adapter.replace(a, now.plusSeconds(135)); assertEquals(2, alarms.scheduledAlarms.size)
        assertTrue(alarms.scheduledAlarms.any { it.triggerAtTime == now.plusSeconds(135).toEpochMilli() })
        RestNotifications(context).cancel(a); assertEquals(1, alarms.scheduledAlarms.size)
        adapter.cancel(b); assertEquals(0, alarms.scheduledAlarms.size)
    }
    @Test fun clickIntentAndBridgeDeliverOnlyValidatedStableSessionID() {
        val adapter = RestNotifications(context)
        var delivered: SessionID? = null
        assertTrue(RestNotificationRoute.deliver(adapter.clickIntent(a)) { delivered = it }); assertEquals(a, delivered)
        assertFalse(RestNotificationRoute.deliver(Intent().setAction(RestNotificationRoute.ACTION).putExtra(RestNotificationRoute.SESSION, "invalid")) { fail() })
        assertFalse(RestNotificationRoute.deliver(Intent()) { fail() })
        assertEquals(setOf(RestNotificationRoute.SESSION), adapter.clickIntent(a).extras!!.keySet())
    }
    @Test fun cancelledOrReplacedLateBroadcastCannotPublishNotification() {
        val adapter = RestNotifications(context)
        val intent = Intent().setAction(RestNotificationRoute.ACTION).putExtra(RestNotificationRoute.SESSION, a.value).putExtra("restDeadline", 1L)
        adapter.cancel(a); adapter.receive(intent)
        assertEquals(0, shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.size)
        assertEquals("休息结束", RestNotifications.TITLE); assertEquals("可以开始下一组了", RestNotifications.BODY)
    }
    @Test @Config(sdk = [33], qualifiers = "zh-rCN") fun api33DeniedPermissionDoesNotScheduleAndNeedsExplicitRequest() {
        shadowOf(context as android.app.Application).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val adapter = RestNotifications(context)
        assertTrue(adapter.needsRuntimePermission()); assertFalse(adapter.enabled())
        adapter.replace(a, Instant.now().plusSeconds(120))
        assertEquals(0, shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.size)
    }
    @Test fun exactAccessUsesExactAlarmAndDeniedAccessFallsBack() {
        val adapter = RestNotifications(context)
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
        adapter.replace(a, Instant.now().plusSeconds(120))
        assertNotEquals(0L, alarms.scheduledAlarms.single().windowLengthMs)
        assertTrue(alarms.scheduledAlarms.single().isAllowWhileIdle)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        adapter.replace(a, Instant.now().plusSeconds(120))
        assertEquals(0L, alarms.scheduledAlarms.single().windowLengthMs)
        assertTrue(alarms.scheduledAlarms.single().isAllowWhileIdle)
    }
    @Test fun dueAlarmChangesOngoingToCountUpAndPostsC19BodyWithPerSessionGroup() {
        val adapter = RestNotifications(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val ongoing = SessionOngoingNotifications(context)
        val end = Instant.now().plusSeconds(120)
        adapter.replace(a, end, "虚构深蹲")
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        val intent = shadowOf(alarms.scheduledAlarms.single().operation).savedIntent
        ongoing.publish(a, com.ignacioli.finecoach.core.systementry.SessionActivityProjection("虚构深蹲", 2, end), end.minusSeconds(10))
        adapter.receive(intent, end.plusSeconds(2))
        val training = manager.activeNotifications.single { it.id == SessionOngoingNotifications.ID }.notification
        assertFalse(training.extras.getBoolean(android.app.Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(end.toEpochMilli(), training.`when`)
        assertEquals("已超时", training.extras.getString(android.app.Notification.EXTRA_SUB_TEXT))
        val rest = manager.activeNotifications.single { it.id == 0 }.notification
        assertTrue(rest.flags and android.app.Notification.FLAG_LOCAL_ONLY != 0)
        assertTrue(rest.publicVersion.flags and android.app.Notification.FLAG_LOCAL_ONLY != 0)
        assertEquals("虚构深蹲 · 可以开始下一组了", rest.extras.getString(android.app.Notification.EXTRA_TEXT))
        assertEquals("可以开始下一组了", rest.publicVersion.extras.getString(android.app.Notification.EXTRA_TEXT))
        assertFalse(rest.publicVersion.extras.toString().contains("虚构深蹲"))
        adapter.replace(b, end)
        val otherIntent = shadowOf(alarms.scheduledAlarms.last().operation).savedIntent
        adapter.receive(otherIntent, end)
        val other = manager.activeNotifications.single { it.tag == b.value && it.id == 0 }.notification
        assertEquals("可以开始下一组了", other.extras.getString(android.app.Notification.EXTRA_TEXT))
        assertNotEquals(rest.group, other.group)
        assertEquals(rest.group, training.group)
    }
    @Test fun disabledRestChannelStillSchedulesAndChangesOngoingWithoutAlert() {
        val adapter = RestNotifications(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(android.app.NotificationChannel(RestNotifications.CHANNEL, "休息提醒", NotificationManager.IMPORTANCE_NONE))
        val end = Instant.now().plusSeconds(120)
        adapter.replace(a, end, "虚构深蹲")
        val alarm = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.single()
        SessionOngoingNotifications(context).publish(a, com.ignacioli.finecoach.core.systementry.SessionActivityProjection("虚构深蹲", 1, end), end.minusSeconds(1))
        adapter.receive(shadowOf(alarm.operation).savedIntent, end)
        assertEquals(1, manager.activeNotifications.size)
        assertEquals("已超时", manager.activeNotifications.single().notification.extras.getString(android.app.Notification.EXTRA_SUB_TEXT))
    }
    @Test fun replacedAlarmCannotSwitchEarlyAndDismissedOngoingStaysDismissedAtDeadline() {
        val adapter = RestNotifications(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        val end = Instant.now().plusSeconds(120)
        adapter.replace(a, end, "虚构深蹲")
        val old = Intent(shadowOf(alarms.scheduledAlarms.single().operation).savedIntent)
        adapter.replace(a, end.plusSeconds(15), "虚构推举")
        adapter.receive(old, end)
        assertTrue(manager.activeNotifications.isEmpty())
        val ongoing = SessionOngoingNotifications(context)
        ongoing.publish(a, com.ignacioli.finecoach.core.systementry.SessionActivityProjection("虚构推举", 1, end.plusSeconds(15)), end)
        ongoing.dismiss(ongoing.deleteIntent(a))
        adapter.receive(shadowOf(alarms.scheduledAlarms.single().operation).savedIntent, end.plusSeconds(15))
        assertEquals(listOf(0), manager.activeNotifications.map { it.id })
        assertEquals("虚构推举 · 可以开始下一组了", manager.activeNotifications.single().notification.extras.getString(android.app.Notification.EXTRA_TEXT))
    }
}

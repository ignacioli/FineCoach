package com.ignacioli.finecoach.notifications

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import com.ignacioli.finecoach.MainActivity
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.domain.common.SessionID
import com.ignacioli.finecoach.features.session.RestNotificationScheduler
import com.ignacioli.finecoach.navigation.RestNotificationRoute
import java.time.Instant
import java.util.Locale
import com.ignacioli.finecoach.core.systementry.SessionActivityProjection

class RestNotifications(private val context: Context) : RestNotificationScheduler {
    companion object {
        const val CHANNEL = "rest-ended"
        private const val DEADLINE = "restDeadline"
        private const val EXERCISE = "restExerciseName"
    }
    fun title(): String = context.getString(R.string.rest_notification_title)
    fun body(): String = context.getString(R.string.rest_notification_body)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val pending = context.getSharedPreferences("rest-notification-deadlines", Context.MODE_PRIVATE)
    init { manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.notification_channel_rest), NotificationManager.IMPORTANCE_DEFAULT)) }
    fun enabled(): Boolean = (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    fun needsRuntimePermission(): Boolean = Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    fun clickIntent(id: SessionID): Intent = Intent(context, MainActivity::class.java).setAction(RestNotificationRoute.ACTION)
        .setIdentifier(id.value).putExtra(RestNotificationRoute.SESSION, id.value)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    private fun alarm(id: SessionID, end: Instant? = null, exerciseName: String = ""): PendingIntent = PendingIntent.getBroadcast(context, 0,
        Intent(context, RestNotificationReceiver::class.java).setAction(RestNotificationRoute.ACTION).setIdentifier(id.value)
            .putExtra(RestNotificationRoute.SESSION, id.value).apply { if (end != null) { putExtra(DEADLINE, end.toEpochMilli()); putExtra(EXERCISE, exerciseName) } },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    override fun replace(sessionID: SessionID, endsAt: Instant) = replace(sessionID, endsAt, "")
    override fun replace(sessionID: SessionID, endsAt: Instant, exerciseName: String) {
        cancel(sessionID)
        if ((!enabled() && !SessionOngoingNotifications(context).enabled()) || endsAt <= Instant.now()) return
        if (!pending.edit().putLong(sessionID.value, endsAt.toEpochMilli()).commit()) return
        val operation = alarm(sessionID, endsAt, exerciseName)
        try {
            if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt.toEpochMilli(), operation)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt.toEpochMilli(), operation)
        } catch (_: SecurityException) {
            // Exact access can be revoked between checking and registration.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt.toEpochMilli(), operation)
        }
    }
    fun pendingDeadline(id: SessionID): Instant? = pending.getLong(id.value, -1).takeIf { it >= 0 }?.let(Instant::ofEpochMilli)
    override fun clear(sessionID: SessionID) {
        cancel(sessionID)
        SessionOngoingNotifications(context).clearRest(sessionID)
    }
    override fun cancel(sessionID: SessionID) {
        pending.edit().remove(sessionID.value).commit()
        alarms.cancel(alarm(sessionID)); manager.cancel(sessionID.value, 0)
    }
    fun receive(intent: Intent, now: Instant = Instant.now()) {
        // Alarm payloads have their own token fields; the activity route accepts only SESSION.
        val id = try {
            if (intent.action != RestNotificationRoute.ACTION || intent.data != null ||
                intent.extras?.keySet() != setOf(RestNotificationRoute.SESSION, DEADLINE, EXERCISE)) null
            else intent.getStringExtra(RestNotificationRoute.SESSION)?.let(SessionID::parse)
        } catch (_: RuntimeException) { null } ?: return
        val deadline = intent.getLongExtra(DEADLINE, -1)
        if (deadline < 0 || pending.getLong(id.value, -2) != deadline || now.toEpochMilli() < deadline) return
        if (!pending.edit().remove(id.value).commit()) return
        SessionOngoingNotifications(context).restEnded(id, Instant.ofEpochMilli(deadline), now)
        if (!enabled()) return
        val click = PendingIntent.getActivity(context, 0, clickIntent(id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val title = title()
        val publicBody = body()
        val locale = context.resources.configuration.locales.get(0) ?: Locale.getDefault()
        try {
            manager.notify(id.value, 0, Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_ms_check_circle)
                .setLocalOnly(true)
                .setContentTitle(title).setContentText(SessionActivityProjection.restEndBody(intent.getStringExtra(EXERCISE), locale))
                .setGroup("session-${id.value}").setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_ms_timer)
                    .setLocalOnly(true)
                    .setContentTitle(title).setContentText(publicBody).build())
                .setContentIntent(click).setAutoCancel(true).build())
        } catch (_: SecurityException) { /* Revocation between permission check and notify leaves training unaffected. */ }
    }
}

class RestNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { RestNotifications(context).receive(intent) }
}

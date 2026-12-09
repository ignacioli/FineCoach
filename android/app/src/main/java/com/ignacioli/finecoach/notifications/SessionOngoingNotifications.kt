package com.ignacioli.finecoach.notifications

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.domain.common.SessionID
import com.ignacioli.finecoach.core.systementry.SessionActivityProjection
import com.ignacioli.finecoach.navigation.SystemEntryRoute
import java.time.Instant
import java.util.Locale

/** System-rendered, allowlisted content only; no foreground service or per-second work. */
class SessionOngoingNotifications(private val context: Context) {
    companion object {
        const val CHANNEL = "session-ongoing"
        const val ID = 1
        const val DELETE = "com.ignacioli.finecoach.DISMISS_SESSION_ACTIVITY"
        const val REQUEST_PROMOTED = "android.requestPromotedOngoing"
        private const val COUNT = "activityCompletedSetCount"
        private const val END = "activityRestEnd"
    }
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val dismissed = context.getSharedPreferences("dismissed-session-activities", Context.MODE_PRIVATE)
    init { manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.notification_channel_session), NotificationManager.IMPORTANCE_LOW)) }
    fun enabled(): Boolean = (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    fun promotionSettingsIntent(): Intent? = if (Build.VERSION.SDK_INT >= 36)
        Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName) else null
    fun deleteIntent(id: SessionID): Intent = Intent(context, SessionOngoingDeleteReceiver::class.java)
        .setAction(DELETE).setIdentifier(id.value).putExtra(SystemEntryRoute.SESSION, id.value)
    fun dismiss(intent: Intent) {
        if (intent.action != DELETE || intent.extras?.keySet() != setOf(SystemEntryRoute.SESSION)) return
        val id = runCatching { SessionID.parse(intent.getStringExtra(SystemEntryRoute.SESSION) ?: return) }.getOrNull() ?: return
        // Commit before returning from deleteIntent; retain only the opaque Session ID.
        dismissed.edit().putBoolean(id.value, true).commit()
        manager.cancel(id.value, ID)
    }
    fun publish(id: SessionID, content: SessionActivityProjection, now: Instant = Instant.now()) {
        if (!enabled() || dismissed.getBoolean(id.value, false)) return
        try { manager.notify(id.value, ID, build(id, content, now)) }
        catch (_: SecurityException) { /* Permission revocation must not interrupt training. */ }
    }
    fun end(id: SessionID) {
        manager.cancel(id.value, ID)
        dismissed.edit().remove(id.value).commit()
    }
    fun cleanup(active: Set<SessionID>) {
        val ids = active.map { it.value }.toSet()
        manager.activeNotifications.filter { it.notification.channelId == CHANNEL && it.tag !in ids }.forEach { manager.cancel(it.tag, it.id) }
        dismissed.edit().also { edit -> dismissed.all.keys.filter { it !in ids }.forEach(edit::remove) }.commit()
    }
    private fun current(id: SessionID): Notification? = manager.activeNotifications.firstOrNull {
        it.tag == id.value && it.id == ID && it.notification.channelId == CHANNEL
    }?.notification
    fun recoverRestEnd(id: SessionID, now: Instant): Instant? {
        RestNotifications(context).pendingDeadline(id)?.let { return it }
        // An already-delivered alarm consumes its pending token; the system notification retains END.
        return current(id)?.extras?.getLong(END, -1)?.takeIf { it >= 0 }?.let(Instant::ofEpochMilli)?.takeIf { it <= now }
    }
    fun clearRest(id: SessionID) {
        val old = current(id)?.takeIf { it.extras.containsKey(END) } ?: return
        if (!enabled() || dismissed.getBoolean(id.value, false)) { manager.cancel(id.value, ID); return }
        val content = SessionActivityProjection(old.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(), old.extras.getInt(COUNT), null)
        try { manager.notify(id.value, ID, build(id, content, Instant.now())) }
        catch (_: SecurityException) { manager.cancel(id.value, ID) }
    }
    fun build(id: SessionID, content: SessionActivityProjection, now: Instant): Notification {
        val locale = context.resources.configuration.locales.get(0) ?: Locale.getDefault()
        fun base(public: Boolean): Notification.Builder = Notification.Builder(context, CHANNEL)
            .setLocalOnly(true)
            .setSmallIcon(R.drawable.ic_ms_timer).setContentTitle(if (public) SessionActivityProjection.genericTitle(locale) else content.title(locale))
            .setGroup("session-${id.value}").setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setShowWhen(false).apply {
                content.restEndsAt?.let { end ->
                    setWhen(end.toEpochMilli()); setUsesChronometer(true); setChronometerCountDown(!content.isOverdue(now))
                }
                if (content.isOverdue(now)) setSubText(SessionActivityProjection.overdueTitle(locale))
            }
        val click = PendingIntent.getActivity(context, 0, SystemEntryRoute(SystemEntryRoute.Page.session, id).intent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return base(false).setContentText(content.secondaryText(now, locale))
            .setPublicVersion(base(true).build()).setContentIntent(click)
            .setDeleteIntent(PendingIntent.getBroadcast(context, 0, deleteIntent(id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .addExtras(Bundle().apply {
                putInt(COUNT, content.completedSetCount)
                content.restEndsAt?.let { putLong(END, it.toEpochMilli()) }
            }).apply {
                if (Build.VERSION.SDK_INT >= 36) {
                    addExtras(Bundle().apply { putBoolean(REQUEST_PROMOTED, true) })
                    setShortCriticalText(content.shortCriticalText(now, locale))
                }
            }.build()
    }
    // The pending rest alarm validates its per-session token before invoking this.
    fun restEnded(id: SessionID, deadline: Instant, now: Instant = Instant.now()) {
        val old = current(id) ?: return
        if (old.extras.getLong(END, Long.MIN_VALUE) != deadline.toEpochMilli()) return
        publish(id, SessionActivityProjection(old.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
            old.extras.getInt(COUNT), deadline), now)
    }
}

class SessionOngoingDeleteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { SessionOngoingNotifications(context).dismiss(intent) }
}

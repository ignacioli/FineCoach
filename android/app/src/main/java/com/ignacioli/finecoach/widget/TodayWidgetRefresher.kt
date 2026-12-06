package com.ignacioli.finecoach.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.*
import androidx.glance.appwidget.updateAll
import com.ignacioli.finecoach.core.application.WidgetRefreshPort
import com.ignacioli.finecoach.core.systementry.WidgetTodayProjection
import java.time.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A single read/update/replan path; no snapshot, business extras or exact alarm permission. */
class TodayWidgetRefresher(
    private val context: Context,
    private val enabled: () -> Boolean = { AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, TodayWidgetReceiver::class.java)).isNotEmpty() },
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val read: suspend (Instant, ZoneId) -> WidgetTodayProjection? = { time, tz -> TodayWidgetData.read(context, time, tz) },
    private val update: suspend () -> Unit = { TodayWidget().updateAll(context) },
    private val schedule: (Instant) -> Unit = { scheduleNext(context, it) },
) : WidgetRefreshPort {
    override suspend fun refresh() = gate.withLock {
        if (!runCatching { enabled() }.getOrDefault(false)) return@withLock
        TodayWidgetRefreshSignal.invalidate()
        // TodayWidget has no stateDefinition: updateAll only recomposes a live session.
        // Its produceState re-reads only after this invalidation. Change both paths together.
        val time = now(); val tz = zone()
        val projection = try { read(time, tz) } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { null }
        try { update() } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) {
            // System host unavailable. Keep the next wake-up; the next render re-reads Room.
        }
        val next = WidgetTodayProjection.timelineDates(projection, time, tz).first { it > time }
        try { schedule(next) } catch (_: RuntimeException) {
            // Alarm service unavailable; startup, mutations and provider update retry without stale data.
        }
    }
    companion object {
        private val gate = Mutex()
        internal fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(context, 0,
            Intent(context, TodayWidgetRefreshReceiver::class.java).setAction(TodayWidgetRefreshReceiver.ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        internal fun scheduleNext(context: Context, time: Instant) {
            val manager = context.getSystemService(AlarmManager::class.java)
            val hasWidgets = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, TodayWidgetReceiver::class.java)).isNotEmpty()
            val intent = alarmIntent(context)
            if (hasWidgets) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time.toEpochMilli(), intent) else manager.cancel(intent)
        }
        internal fun receive(receiver: BroadcastReceiver, context: Context) {
            val pending = receiver.goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try { TodayWidgetRefresher(context.applicationContext).refresh() } finally { pending.finish() }
            }
        }
    }
}
class TodayWidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION) TodayWidgetRefresher.receive(this, context)
    }
    companion object { const val ACTION = "com.ignacioli.finecoach.WIDGET_REFRESH" }
}

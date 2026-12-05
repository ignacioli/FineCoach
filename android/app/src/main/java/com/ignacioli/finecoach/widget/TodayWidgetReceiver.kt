package com.ignacioli.finecoach.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onUpdate(context: android.content.Context, manager: android.appwidget.AppWidgetManager, ids: IntArray) {
        super.onUpdate(context, manager, ids)
        context.sendBroadcast(android.content.Intent(context, TodayWidgetRefreshReceiver::class.java).setAction(TodayWidgetRefreshReceiver.ACTION))
    }
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

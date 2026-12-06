package com.ignacioli.finecoach.navigation

import android.content.Intent
import com.ignacioli.finecoach.core.domain.common.SessionID

object RestNotificationRoute {
    const val ACTION = "com.ignacioli.finecoach.REST_ENDED"
    const val SESSION = "restSessionID"
    fun parse(intent: Intent?): SessionID? = try {
        if (intent?.action != ACTION || intent.data != null || intent.extras?.keySet() != setOf(SESSION)) null
        else intent.getStringExtra(SESSION)?.let(SessionID::parse)
    } catch (_: RuntimeException) { null }
    fun deliver(intent: Intent?, onSession: (SessionID) -> Unit): Boolean {
        val id = parse(intent) ?: return false
        onSession(id); return true
    }
}

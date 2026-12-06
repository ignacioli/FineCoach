package com.ignacioli.finecoach.navigation

import android.content.Context
import android.content.Intent
import com.ignacioli.finecoach.MainActivity
import com.ignacioli.finecoach.core.application.InstallState
import com.ignacioli.finecoach.core.domain.common.SessionID

/** A fixed page and opaque identifier; no display names or arbitrary route strings. */
data class SystemEntryRoute(val page: Page, val sessionID: SessionID? = null) {
    enum class Page { today, startTraining, continueTraining, session }
    init { require((page == Page.session) == (sessionID != null)) }
    fun intent(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(ACTION)
        .setIdentifier(sessionID?.value ?: page.name).putExtra(PAGE, page.name).apply {
            sessionID?.let { putExtra(SESSION, it.value) }
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
    fun destination(state: InstallState, active: Set<SessionID>): String? {
        if (state != InstallState.COACH) return null
        return when (page) {
            Page.today, Page.startTraining -> S1Routes.TODAY
            Page.continueTraining -> active.singleOrNull()?.let(S1Routes::activeSession) ?: S1Routes.TODAY
            Page.session -> sessionID?.takeIf { it in active }?.let(S1Routes::activeSession)
        }
    }
    companion object {
        const val ACTION = "com.ignacioli.finecoach.SYSTEM_ENTRY"
        const val PAGE = "systemEntryPage"
        const val SESSION = "systemEntrySessionID"
        fun parse(intent: Intent?): SystemEntryRoute? = try {
            if (intent?.action != ACTION || intent.data != null) null else {
                val page = intent.getStringExtra(PAGE)?.let { raw -> Page.entries.firstOrNull { it.name == raw } }
                val keys = if (page == Page.session) setOf(PAGE, SESSION) else setOf(PAGE)
                if (page == null || intent.extras?.keySet() != keys) null else {
                    val id = if (page == Page.session) intent.getStringExtra(SESSION)?.let(SessionID::parse) else null
                    if (page == Page.session && id == null) null else SystemEntryRoute(page, id)
                }
            }
        } catch (_: RuntimeException) { null }
    }
}

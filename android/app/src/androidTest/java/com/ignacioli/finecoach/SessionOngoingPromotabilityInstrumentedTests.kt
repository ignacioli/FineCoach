// fictional-data: synthetic exercise and opaque Session ID; builds only, never posts or reads records.
package com.ignacioli.finecoach

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ignacioli.finecoach.core.domain.common.SessionID
import com.ignacioli.finecoach.core.systementry.SessionActivityProjection
import com.ignacioli.finecoach.notifications.SessionOngoingNotifications
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Host runs explicitly on API 36+; unsupported environments fail rather than skip. */
@RunWith(AndroidJUnit4::class)
class SessionOngoingPromotabilityInstrumentedTests {
    @Test fun actualApi36PlatformAcceptsTheApprovedUncoloredPrivateTemplate() {
        check(Build.VERSION.SDK_INT >= 36) { "This platform contract requires API 36+" }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val adapter = SessionOngoingNotifications(context)
        val id = SessionID.parse("abcde000-0000-4000-8000-000000000099")
        val now = Instant.parse("2026-12-05T08:00:00Z")
        for (content in listOf(
            SessionActivityProjection("", 0, null),
            SessionActivityProjection("虚构深蹲", 2, null),
            SessionActivityProjection("虚构深蹲", 2, now.plusSeconds(120)),
            SessionActivityProjection("虚构深蹲", 2, now.minusSeconds(30)),
        )) {
            val notification = adapter.build(id, content, now)
            assertTrue(notification.extras.getBoolean(SessionOngoingNotifications.REQUEST_PROMOTED))
            assertTrue(notification.hasPromotableCharacteristics())
            assertFalse(notification.extras.getBoolean(android.app.Notification.EXTRA_COLORIZED))
            assertEquals("训练中", notification.publicVersion.extras.getString(android.app.Notification.EXTRA_TITLE))
        }
    }
}

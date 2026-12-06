// fictional-data: invented opaque Session IDs only; no personal content in Intent payloads.
package com.ignacioli.finecoach.navigation

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.MainActivity
import com.ignacioli.finecoach.core.application.InstallState
import com.ignacioli.finecoach.core.domain.common.SessionID
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class SystemEntryRouteTests {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val id = SessionID.parse("abcde000-0000-4000-8000-000000000001")
    private val second = SessionID.parse("abcde000-0000-4000-8000-000000000002")
    @Test fun fixedShapeRoundTripsWithOnlyPageAndOpaqueID() {
        for (page in SystemEntryRoute.Page.entries) {
            val request = SystemEntryRoute(page, if (page == SystemEntryRoute.Page.session) id else null)
            val intent = request.intent(context)
            assertEquals(request, SystemEntryRoute.parse(intent))
            assertEquals(if (page == SystemEntryRoute.Page.session) setOf(SystemEntryRoute.PAGE, SystemEntryRoute.SESSION) else setOf(SystemEntryRoute.PAGE), intent.extras!!.keySet())
            assertNull(intent.data)
            assertEquals(MainActivity::class.java.name, intent.component!!.className)
        }
    }
    @Test fun malformedUnknownOrExtraPayloadIsIgnored() {
        val valid = SystemEntryRoute(SystemEntryRoute.Page.session, id).intent(context)
        val malformed = listOf(null, Intent(), Intent(valid).setAction("fictional"),
            Intent(valid).putExtra(SystemEntryRoute.PAGE, "unknown"), Intent(valid).putExtra(SystemEntryRoute.PAGE, 42),
            Intent(valid).putExtra(SystemEntryRoute.SESSION, "bad"), Intent(valid).putExtra(SystemEntryRoute.SESSION, 42),
            Intent(valid).apply { removeExtra(SystemEntryRoute.SESSION) },
            Intent(valid).putExtra("studentName", "虚构姓名"), Intent(valid).setData(Uri.parse("finecoach://untrusted")),
            SystemEntryRoute(SystemEntryRoute.Page.today).intent(context).putExtra(SystemEntryRoute.SESSION, id.value))
        malformed.forEach { assertNull(SystemEntryRoute.parse(it)) }
    }
    @Test fun endedOrAbandonedSessionOnlyOpensAppAndCannotCreateTraining() {
        assertNull(SystemEntryRoute(SystemEntryRoute.Page.session, id).destination(InstallState.COACH, emptySet()))
        assertNull(SystemEntryRoute(SystemEntryRoute.Page.session, id).destination(InstallState.COACH, setOf(second)))
        assertEquals(S1Routes.activeSession(id), SystemEntryRoute(SystemEntryRoute.Page.session, id).destination(InstallState.COACH, setOf(id, second)))
    }
    @Test fun todayStartAndContinueUseApprovedActiveCountRules() {
        assertEquals(S1Routes.TODAY, SystemEntryRoute(SystemEntryRoute.Page.today).destination(InstallState.COACH, setOf(id)))
        assertEquals(S1Routes.TODAY, SystemEntryRoute(SystemEntryRoute.Page.startTraining).destination(InstallState.COACH, setOf(id)))
        val request = SystemEntryRoute(SystemEntryRoute.Page.continueTraining)
        assertEquals(S1Routes.TODAY, request.destination(InstallState.COACH, emptySet()))
        assertEquals(S1Routes.activeSession(id), request.destination(InstallState.COACH, setOf(id)))
        assertEquals(S1Routes.TODAY, request.destination(InstallState.COACH, setOf(id, second)))
    }
    @Test fun viewerAndUnselectedNeverExposeCoachDestination() {
        for (state in listOf(InstallState.VIEWER, InstallState.UNSELECTED)) for (page in SystemEntryRoute.Page.entries) {
            assertNull(SystemEntryRoute(page, if (page == SystemEntryRoute.Page.session) id else null).destination(state, setOf(id)))
        }
    }
    @Test fun mainActivityReceivesColdAndHotIntentsAndConsumesAfterReadiness() {
        val request = SystemEntryRoute(SystemEntryRoute.Page.session, id)
        val controller = Robolectric.buildActivity(MainActivity::class.java, request.intent(context)).create()
        try {
            val activity = controller.get()
            assertEquals(request, activity.systemEntryRoute)
            activity.consumeSystemEntryRoute()
            assertNull(activity.systemEntryRoute)
            assertNull(SystemEntryRoute.parse(activity.intent))
            val hot = SystemEntryRoute(SystemEntryRoute.Page.continueTraining)
            controller.newIntent(hot.intent(context))
            assertEquals(hot, activity.systemEntryRoute)
            controller.newIntent(Intent().setAction(SystemEntryRoute.ACTION).putExtra(SystemEntryRoute.PAGE, "bad"))
            assertNull(activity.systemEntryRoute)
        } finally { controller.destroy() }
    }
}

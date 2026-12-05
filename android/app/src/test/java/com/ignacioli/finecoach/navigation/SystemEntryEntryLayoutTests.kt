// fictional-data: isolated Room with invented students and opaque Session IDs only.
package com.ignacioli.finecoach.navigation

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.*
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.designsystem.FineCoachTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-notnight-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SystemEntryEntryLayoutTests {
    @get:Rule(order = 0) val privacy: org.junit.rules.TestRule = InsightTestPrivacyRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()
    private var pending by mutableStateOf<SystemEntryRoute?>(null)
    @Test fun coldPendingAndHotTapRouteOnlyAfterRecoveryAndEndedSessionDoesNotCreateOne() {
        val f = T008Fixture()
        try {
            val context = ApplicationProvider.getApplicationContext<Context>()
            lateinit var graph: S1AppGraph
            var id = SessionID.parse("abcde000-0000-4000-8000-000000000099")
            f.test {
                f.student(1)
                graph = S1AppGraph(f.db, f.clock, f.ids, f.generation, context)
                id = f.ok(graph.active.startOrOpen(f.studentID(1), setOf(BodyPart.chest))).sessionID
            }
            pending = SystemEntryRoute(SystemEntryRoute.Page.session, id)
            compose.setContent { FineCoachTheme { S1App(graph, systemEntry = pending, consumeSystemEntry = { pending = null }) } }
            fun exists(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            fun await(tag: String) { compose.waitUntil(15_000) { exists(tag) } }
            await("active-destination-${id.value}"); await("session-add-exercise")
            compose.runOnIdle { assertNull(pending); pending = SystemEntryRoute(SystemEntryRoute.Page.today) }
            await("today-content")
            compose.runOnIdle { pending = SystemEntryRoute.parse(SystemEntryRoute(SystemEntryRoute.Page.session, id).intent(context)) }
            await("session-add-exercise")
            compose.runOnIdle { pending = SystemEntryRoute(SystemEntryRoute.Page.today) }
            await("today-content")
            f.test {
                val current = f.ok(graph.sessions.find(id))!!
                f.ok(graph.finisher.abandonEmpty(id, current.revision, true))
            }
            compose.runOnIdle { pending = SystemEntryRoute(SystemEntryRoute.Page.session, id) }
            compose.waitUntil(15_000) { pending == null }
            compose.onNodeWithTag("today-content", useUnmergedTree = true).assertIsDisplayed()
            f.test { assertTrue(f.ok(graph.sessions.listActiveSessions()).isEmpty()); assertEquals(1L, f.count("sessions")) }
        } finally {
            compose.runOnUiThread { compose.activity.setContent {} }; compose.waitForIdle()
            f.close(); S1Runtime.resetForTest()
        }
    }
}

// fictional-data: all names, sessions and PNG content use ShareReportFixture's fictional history.
package com.ignacioli.finecoach

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.width
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.ignacioli.finecoach.core.reporting.*
import com.ignacioli.finecoach.core.application.toDomain
import com.ignacioli.finecoach.features.share.*
import com.ignacioli.finecoach.designsystem.FineCoachTheme
import com.ignacioli.finecoach.platform.files.*
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.security.MessageDigest
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],qualifiers="zh-rCN-w390dp-h844dp-notnight-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShareReportEntryLayoutTests {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private var previousLocale: Locale? = null
    @Before fun lockChineseLocale() { previousLocale = Locale.getDefault(); Locale.setDefault(Locale.SIMPLIFIED_CHINESE) }
    @After fun restoreLocale() { previousLocale?.let(Locale::setDefault) }
    private fun node(tag: String)=compose.onNodeWithTag(tag,true)
    @Test fun settingsChecksAndTogglesUpdateTheProjectionAndGeneratePreview() {
        val f=ShareReportFixture(); val state=f.state()
        var generated=false
        compose.setContent { FineCoachTheme { ShareReportSettingsScreen(state,f.zone,{},{generated=true}) } }
        node("share-record").performScrollTo().assertHasClickAction().performClick()
        compose.runOnIdle { assertNull(state.dto.studentDisplayName); assertNull(state.dto.sessionDateUTC) }
        node("share-exercises").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(state.dto.exercises.isEmpty()) }
        node("share-summary").performScrollTo().performClick()
        node("share-volume").performScrollTo().performClick()
        node("share-bests").performScrollTo().performClick()
        node("share-gains").performScrollTo().performClick()
        compose.runOnIdle { assertNotNull(state.dto.trainingVolume); assertFalse(state.dto.gainRows.isEmpty()); assertFalse(state.dto.personalBests.isEmpty()) }
        val body=node("share-settings-content").getUnclippedBoundsInRoot()
        assertEquals(body.width,node("share-generate").getUnclippedBoundsInRoot().width)
        node("share-generate").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(generated) }
    }
    @Test fun previewShareAndDoneAreVisibleAndFillWidth() {
        val f=ShareReportFixture(); var shared=0; var done=0
        compose.setContent { FineCoachTheme { ShareReportPreviewScreen(f.dto(),f.zone,{}, {shared++},{done++}) } }
        node("share-preview-trailing").assertIsDisplayed().assertHasClickAction().performClick()
        node("share-done").assertIsDisplayed().assertHasClickAction()
        assertEquals(node("share-done-container").getUnclippedBoundsInRoot().width,node("share-done").getUnclippedBoundsInRoot().width)
        node("share-done").performClick()
        compose.runOnIdle { assertEquals(1,shared); assertEquals(1,done) }
    }
    @Test fun chosenAndCancelledHandoffsStayOnPreviewAndAlwaysCloseTheLease() {
        val f=ShareReportFixture(); val state=f.state(); state.preview=true
        val cache=File(compose.activity.cacheDir,"fictional-share-test").apply { mkdirs() }
        val png=listOf(137,80,78,71,13,10,26,10,0).map { it.toByte() }.toByteArray()
        for (handoff in ShareReportHandoff.entries) {
            var used=emptyList<File>()
            runBlocking { state.share(cache,ShareReportRenderer { listOf(png) },object:ShareReportFiles {
                override suspend fun share(files: List<File>): ShareReportHandoff { used=files; assertTrue(files.all { it.isFile }); return handoff }
            }) }
            assertTrue(state.preview); assertTrue(used.none { it.exists() }); assertFalse(state.busy)
            assertEquals(if(handoff==ShareReportHandoff.selected) "已交给系统分享" else "未发送 · 重试",state.outcome(compose.activity))
        }
    }
    @Test fun retryIsVisibleAfterCancellation() {
        val f=ShareReportFixture(); var retried=false
        compose.setContent { FineCoachTheme { ShareReportPreviewScreen(f.dto(),f.zone,{}, {retried=true},{},outcome=compose.activity.getString(R.string.share_outcome_not_sent)) } }
        node("share-result-retry").performScrollTo().assertIsDisplayed().assertHasClickAction().performClick()
        compose.runOnIdle { assertTrue(retried) }
    }
    @Test fun blockPaginationKeepsActionsWholeAndFooterOnlyOnLastPage() {
        val result=splitReportBlocks(listOf(500,4000,4000,100))
        assertEquals(listOf(listOf(0,1),listOf(2,3)),result)
        assertThrows(IllegalArgumentException::class.java) { splitReportBlocks(listOf(8001)) }
        assertEquals(listOf(listOf(0)),splitReportBlocks(listOf(8000)))
        assertEquals(listOf(listOf(0,1)),splitReportBlocks(listOf(3800,3800),pagePadding=128,spacingBefore=listOf(0,48)))
        assertEquals(listOf(listOf(0),listOf(1)),splitReportBlocks(listOf(3900,3900),pagePadding=128,spacingBefore=listOf(0,100)))
    }
    @Test fun summaryAndHistoryVisibleEntriesProjectTheSameDurableSession() {
        val f=S3GainsCaptureFixture()
        try {
            f.finishForSummary()
            var summaryEntered=false; var historyEntered=false; var skipped=false
            compose.setContent { FineCoachTheme {
                com.ignacioli.finecoach.features.session.SessionSummaryScreen(f.summary,f.content.session.sessionID,{}, {skipped=true}, onShare={summaryEntered=true})
            } }
            compose.waitUntil(15_000) { !f.summary.busy && f.summary.detail != null }
            node("summary-share").assertIsDisplayed().assertHasClickAction().performClick()
            compose.waitUntil(15_000) { summaryEntered }
            val first=ShareReportPolicy.makeDTO(com.ignacioli.finecoach.core.domain.training.CompletedSession.make(
                f.summary.detail!!.content.toDomain().session,com.ignacioli.finecoach.core.domain.common.NormalizedName.parse("虚构学员")), gains=f.summary.gains)
            node("summary-skip-share").assertIsDisplayed().performClick()
            compose.waitUntil(15_000) { skipped }
            val students=com.ignacioli.finecoach.core.application.StudentUseCases(com.ignacioli.finecoach.storage.repository.StudentRepository(f.room.db,f.room.clock),f.room.clock,f.room.ids)
            lateinit var history: com.ignacioli.finecoach.features.history.HistoryUiState
            f.room.test { history=com.ignacioli.finecoach.features.history.HistoryUiState(f.room.historyCases,null,students,
                com.ignacioli.finecoach.core.application.ProgressUseCases(f.room.history,f.room.sessions),f.room.zone) }
            compose.runOnUiThread { compose.activity.setContent { FineCoachTheme {
                com.ignacioli.finecoach.features.history.HistoryDetailScreen(history,f.content.session.sessionID,f.room.zone,{},onShare={historyEntered=true})
            } } }
            compose.waitUntil(15_000) { !history.busy && history.detail != null }
            node("history-detail-trailing").assertIsDisplayed().assertHasClickAction().performClick()
            compose.runOnIdle { assertTrue(historyEntered) }
            val second=ShareReportPolicy.makeDTO(com.ignacioli.finecoach.core.domain.training.CompletedSession.make(
                history.detail!!.content.toDomain().session,com.ignacioli.finecoach.core.domain.common.NormalizedName.parse(history.studentName)), gains=history.gains)
            assertEquals(first,second)
        } finally { f.close() }
    }
    @Test fun fixedDensityProductionRendererProducesTwoIdenticalNonblankPngs() {
        val f=ShareReportFixture(); var failure: Throwable?=null; var finished=false
        var pngs: List<ByteArray> = emptyList()
        lateinit var scope: CoroutineScope
        compose.setContent { scope=rememberCoroutineScope(); FineCoachTheme {} }
        compose.runOnIdle { scope.launch {
            try {
                val renderer=ComposeShareReportRenderer(compose.activity,f.zone)
                val a=renderer.render(f.dto()); val b=renderer.render(f.dto())
                assertEquals(a.size,b.size)
                for(i in a.indices) assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(a[i]),MessageDigest.getInstance("SHA-256").digest(b[i]))
                pngs=a
            } catch(t: Throwable) { failure=t } finally { finished=true }
        } }
        compose.waitUntil(30_000) { finished }
        failure?.let { throw it }
        assertTrue(pngs.isNotEmpty())
        val bitmap=android.graphics.BitmapFactory.decodeByteArray(pngs[0],0,pngs[0].size)
        assertEquals(780,bitmap.width); assertTrue(bitmap.height in 1..8000)
        var ink=0
        for(y in 0 until bitmap.height step 4) for(x in 0 until bitmap.width step 4) if(bitmap.getPixel(x,y)!=android.graphics.Color.WHITE) ink++
        assertTrue("Nonblank exported card",ink>100); bitmap.recycle()
    }
}

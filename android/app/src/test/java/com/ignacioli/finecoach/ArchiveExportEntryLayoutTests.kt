// fictional-data: isolated synthetic projection and durable Room fixture, no personal data.
package com.ignacioli.finecoach

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.width
import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.features.archiveexport.*
import com.ignacioli.finecoach.features.students.StudentDetailScreen
import com.ignacioli.finecoach.designsystem.FineCoachTheme
import com.ignacioli.finecoach.platform.files.*
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.*
import java.util.UUID
import java.io.File

internal fun archiveFixture(encode: (List<com.ignacioli.finecoach.core.interop.fcbk.InteropFrame>,String)->ByteArray = { frames,password -> com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec.encode(frames,password) }) = ArchiveExportState(ArchiveSource(ArchiveStudent("王小明","male"),listOf(ArchiveSession(Instant.parse("2025-09-25T07:00:00Z"),"2025-09-25",60,listOf("chest"),"虚构学员课后总结",
    listOf(ArchiveSection("虚构分区",listOf(ArchiveExercise(null,"oneOff",false,"虚构动作",null,"reps",listOf(ArchiveSet("repetitions","none",repetitionCount="8")))))))),
    listOf(ArchiveMetric("fictional-metric","weight",null,null,listOf(ArchiveMeasurement("2025-09-25","60","kg"))))),
    { ArchiveIdentity(UUID(0,1),UUID(0,2)) },{ Instant.parse("2025-09-26T02:00:00Z") },ZoneId.of("Asia/Shanghai"),androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir,encode)

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],qualifiers="zh-rCN-w390dp-h844dp-notnight-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArchiveExportEntryLayoutTests {
    @get:Rule(order=0) val privacy: org.junit.rules.TestRule=InsightTestPrivacyRule()
    @get:Rule(order=1) val compose=createAndroidComposeRule<ComponentActivity>()
    private fun node(tag:String)=compose.onNodeWithTag(tag,true)
    private fun show(state:ArchiveExportState)=compose.setContent { FineCoachTheme { ArchiveExportScreen(state,{}, {}, {}) } }
    private fun await(step:ArchiveExportStep,state:ArchiveExportState) { compose.waitUntil(15000) { state.step==step && !state.busy } }
    @Test fun studentEntryIsVisibleClickableAndUsesRowWidth() {
        StudentDetailS3Fixture().use { f ->
            var opened=false
            compose.setContent { FineCoachTheme { StudentDetailScreen(f.state,{}, {},autoLoad=false,onArchiveExport={opened=true}) } }
            node("studentDetail.archiveExport").performScrollTo().assertIsDisplayed().assertHasClickAction()
            assertEquals(node("studentDetail.body").getUnclippedBoundsInRoot().width,node("studentDetail.archiveExport").getUnclippedBoundsInRoot().width)
            node("studentDetail.archiveExport").performClick()
            compose.runOnIdle { assertTrue(opened) }
            compose.runOnUiThread { compose.activity.setContent {} }
            compose.waitForIdle()
        }
    }
    @Test fun selectionPreviewFactsAndPasswordMismatchHaveVisibleControlsAndWidths() {
        val state=archiveFixture(); show(state)
        compose.runOnIdle { assertEquals(7,state.effective.size); assertTrue(state.expanded.isEmpty()) }
        node("archive-group-0-expand").performClick()
        node("archive-module-displayName").performClick()
        compose.runOnIdle { assertFalse(ArchiveModule.displayName in state.effective) }
        assertEquals(node("archive-content").getUnclippedBoundsInRoot().width,node("archive-preview").getUnclippedBoundsInRoot().width)
        node("archive-preview").performClick(); await(ArchiveExportStep.preview,state)
        node("archive-continue").assertIsDisplayed().performClick()
        node("archive-confirm-facts").assertIsDisplayed().performClick()
        node("archive-password").performTextInput("fictional-password")
        node("archive-confirmation").performTextInput("fictional-different")
        node("archive-generate").assertIsDisplayed().performClick()
        compose.waitUntil { state.passwordIssueRes != null }
        compose.onNodeWithText("两次输入的密码不一致",true).assertIsDisplayed()
        compose.runOnIdle { assertEquals(ArchiveExportStep.password,state.step) }
    }
    @Test fun fourDeliveryStatesAreRenderedAndHandoffAlwaysCleansPrivateFiles() {
        val state=archiveFixture()
        runBlocking { state.preview(); state.continueFlow(); state.continueFlow(); state.password="fictional-password"; state.confirmation=state.password; state.generate() }
        show(state)
        node("archive-result-generated").assertExists()
        assertEquals(node("archive-content").getUnclippedBoundsInRoot().width,node("archive-share").getUnclippedBoundsInRoot().width)
        var used=emptyList<File>()
        fun handoff(result:ArchiveExportHandoff, fail:Boolean=false) = object:ArchiveExportFiles {
            override suspend fun share(files:List<File>):ArchiveExportHandoff { used=files; assertTrue(files.all { it.isFile }); if(fail) error("Fictional adapter failure"); return result }
        }
        runBlocking { state.deliver(compose.activity.cacheDir,handoff(ArchiveExportHandoff.cancelled)) }
        compose.waitForIdle(); node("archive-result-cancelled").assertExists(); assertTrue(used.none { it.exists() })
        node("archive-share").performScrollTo().assertHasClickAction()
        runBlocking { state.deliver(compose.activity.cacheDir,handoff(ArchiveExportHandoff.selected,true)) }
        compose.waitForIdle(); node("archive-result-failed").assertExists(); assertTrue(used.none { it.exists() })
        runBlocking { state.deliver(compose.activity.cacheDir,handoff(ArchiveExportHandoff.selected)) }
        compose.waitForIdle(); node("archive-result-handedToSystem").assertExists(); node("archive-done").assertIsDisplayed(); assertTrue(used.none { it.exists() })
        assertTrue(state.password.isEmpty() && state.confirmation.isEmpty()); state.leave()
    }
}

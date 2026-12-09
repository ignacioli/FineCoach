// fictional-data: in-memory document bytes and callback counters only.
package com.ignacioli.finecoach

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.width
import com.ignacioli.finecoach.designsystem.*
import com.ignacioli.finecoach.features.backup.*
import com.ignacioli.finecoach.features.settings.*
import com.ignacioli.finecoach.platform.files.BackupFiles
import com.ignacioli.finecoach.storage.backup.BackupOperations
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],qualifiers="zh-rCN-w390dp-h900dp-notnight-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackupEntryLayoutTests {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private var previousLocale: Locale? = null
    @Before fun lockChineseLocale() { previousLocale = Locale.getDefault(); Locale.setDefault(Locale.SIMPLIFIED_CHINESE) }
    @After fun restoreLocale() { previousLocale?.let(Locale::setDefault) }
    private var creates=0; private var restores=0; private var exports=0
    private var content: ByteArray?=null
    private var created=false
    private val files=object: BackupFiles {
        override suspend fun create(name: String, content: ByteArray): Boolean { assertTrue(name.matches(Regex("FineCoach-Backup-[0-9a-f-]+\\.fcbackup"))); creates++; return created }
        override suspend fun open()=content
    }
    private val operations=object: BackupOperations {
        override suspend fun export(password: String): ByteArray { exports++; return byteArrayOf(70,67,66,75) }
        override suspend fun restore(content: ByteArray,password: String) { restores++ }
    }
    private fun state()=BackupState(files,operations)
    private fun show(state: BackupState) { compose.setContent { FineCoachTheme { BackupScreen(state,{}) } } }
    @Test fun settingsEntryIsVisibleClickableAndFullWidth() {
        var opened=0
        val state=ReminderSettingsState { ReminderSettingsState.Status.enabled }
        compose.setContent { FineCoachTheme { ReminderSettingsWithBackup(state,{},onBackup={opened++},onOpenSettings={false}) } }
        compose.onNodeWithTag("settings-backup").assertIsDisplayed().assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals(1,opened) }
        compose.assertFullContentWidth("settings-backup","settings-content")
        compose.onNodeWithTag("settings-backup").assertHeightIsEqualTo(FcComponentMetrics.hub)
        compose.onAllNodesWithText("上次备份", substring=true).assertCountEquals(0)
        val row=compose.onNodeWithTag("settings-backup").getUnclippedBoundsInRoot()
        val title=compose.onNodeWithText("备份与恢复",useUnmergedTree=true).getUnclippedBoundsInRoot()
        assertEquals((row.top+row.bottom)/2,(title.top+title.bottom)/2)
    }
    @Test fun exportRejectsShortAndMismatchedPasswordsWithoutOpeningPicker() {
        val state=state(); show(state)
        compose.onAllNodesWithTag("conformance:Primary button").onFirst().assertIsDisplayed()
        assertEquals(compose.onNodeWithTag("backup-content").getUnclippedBoundsInRoot().width,
            compose.onAllNodesWithTag("conformance:Primary button").onFirst().getUnclippedBoundsInRoot().width)
        compose.runOnIdle { state.password="short" }
        compose.onAllNodesWithTag("conformance:Primary button").onFirst().performClick()
        compose.waitForIdle()
        compose.runOnIdle { state.password="fictional-data"; state.confirmation="different" }
        compose.onAllNodesWithTag("conformance:Primary button").onFirst().performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("两次输入的口令不一致。").assertIsDisplayed()
        assertEquals(0,exports); assertEquals(0,creates)
    }
    @Test fun exportCancelHasNoResultAndSuccessfulHandoffClearsPasswords() {
        val state=state(); show(state)
        compose.runOnIdle { state.password="fictional-data"; state.confirmation="fictional-data" }
        compose.onAllNodesWithTag("conformance:Primary button").onFirst().performScrollTo().performClick()
        compose.waitForIdle()
        assertNull(state.exportResult); assertNull(state.exportError)
        created=true
        compose.runOnIdle { state.password="fictional-data"; state.confirmation="fictional-data" }
        compose.onAllNodesWithTag("conformance:Primary button").onFirst().performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("已交给系统文件",state.exportResult(compose.activity)); assertTrue(state.password.isEmpty() && state.confirmation.isEmpty())
    }
    @Test fun restorePickerCancelAndWrongMagicNeverMutateData() {
        val state=state(); show(state)
        compose.onNodeWithTag("conformance:Secondary button").performScrollTo().assertHasClickAction().performClick()
        compose.waitForIdle(); assertNull(state.restoreError)
        content=byteArrayOf(70,67,80,65)
        compose.onNodeWithTag("conformance:Secondary button").performClick()
        compose.waitForIdle()
        assertEquals("这不是精练教练备份文件，当前数据未改变。",state.restoreError(compose.activity))
        assertEquals(0,restores)
    }
    @Test fun restoreRequiresVisibleConfirmationAndCancelDoesNotWrite() {
        content=byteArrayOf(70,67,66,75)
        val state=state(); runBlocking { state.pick() }; show(state)
        compose.onAllNodesWithTag("conformance:Primary button").onLast().performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("backup-confirm-cancel-visual",useUnmergedTree=true).assertHeightIsEqualTo(FcSpacing.space8+FcSpacing.space1)
        compose.onNodeWithTag("backup-confirm-cancel").assertIsDisplayed().assertHeightIsAtLeast(FcComponentMetrics.touch).assertHasClickAction().performClick()
        assertEquals(0,restores)
        compose.onAllNodesWithTag("conformance:Primary button").onLast().performClick()
        compose.onNodeWithTag("backup-confirm-accept-visual",useUnmergedTree=true).assertHeightIsEqualTo(FcSpacing.space8+FcSpacing.space1)
        compose.onNodeWithTag("backup-confirm-accept").assertIsDisplayed().assertHeightIsAtLeast(FcComponentMetrics.touch).assertHasClickAction().performClick()
        compose.waitForIdle(); assertEquals(1,restores); assertEquals("恢复完成",state.restoreResult(compose.activity))
        compose.assertFullContentWidth("conformance:Secondary button","backup-content")
        assertEquals(compose.onNodeWithTag("backup-content").getUnclippedBoundsInRoot().width,
            compose.onAllNodesWithTag("conformance:Primary button").onLast().getUnclippedBoundsInRoot().width)
    }
    @Test fun failedRestoreRetryIsVisibleAndOnlyRequestsConfirmation() {
        val state=backupFailureFixture(); show(state)
        compose.onNodeWithTag("backup-result-retry").performScrollTo().assertIsDisplayed().assertHasClickAction().performClick()
        compose.onNodeWithTag("backup-confirm-cancel").assertIsDisplayed().performClick()
        assertFalse(state.confirming)
        assertEquals(0,restores)
    }
    @Test fun leavingClearsTheSelectedDocumentBytesInPlace() {
        val original=byteArrayOf(70,67,66,75,1,2,3,4)
        content=original
        val state=state()
        runBlocking { state.pick() }
        assertTrue(original.any { it.toInt()!=0 })
        state.leave()
        assertTrue(original.all { it.toInt()==0 })
    }
    @Test fun backupRouteSurvivesStateRecreationAndExternalNavigationResetsIt() {
        val fixture=T008Fixture()
        S1Runtime.resetForTest()
        try {
            lateinit var graph:S1AppGraph
            fixture.test { graph=S1AppGraph(fixture.db,fixture.clock,fixture.ids,fixture.generation,
                androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>(),java.time.ZoneOffset.UTC) }
            val revision=mutableStateOf(0)
            val restoration=StateRestorationTester(compose)
            fun await(tag:String) = compose.waitUntil(15_000) {
                compose.onAllNodesWithTag(tag,useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty()
            }
            restoration.setContent { FineCoachTheme { S1App(graph,appointmentNotificationRevision=revision.value) } }
            await("today-settings")
            compose.onNodeWithTag("today-settings").performClick()
            await("settings-backup")
            compose.onNodeWithTag("settings-backup").performClick()
            await("backup-content")
            restoration.emulateSavedInstanceStateRestore()
            await("backup-content")
            compose.onNodeWithTag("backup-content").assertIsDisplayed()
            compose.runOnIdle { revision.value++ }
            await("today-settings")
            compose.onNodeWithTag("backup-content").assertDoesNotExist()
            compose.onNodeWithTag("today-settings").performClick()
            await("settings-backup")
            compose.onNodeWithTag("settings-backup").assertIsDisplayed()
            compose.onNodeWithTag("backup-content").assertDoesNotExist()
        } finally {
            compose.runOnUiThread { compose.activity.setContent {} }
            compose.waitForIdle()
            fixture.close()
            S1Runtime.resetForTest()
        }
    }
}

// fictional-data: isolated synthetic FCPA archives, Room fixtures, and Compose v2 UI interactions only.
package com.ignacioli.finecoach

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec
import com.ignacioli.finecoach.designsystem.FineCoachTheme
import com.ignacioli.finecoach.features.archiveimport.*
import com.ignacioli.finecoach.platform.files.ArchiveImportFiles
import com.ignacioli.finecoach.platform.files.SelectedArchiveFile
import com.ignacioli.finecoach.storage.FineCoachDatabase
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-notnight-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArchiveImportEntryLayoutTests {
    @get:Rule(order = 0) val privacy: org.junit.rules.TestRule = InsightTestPrivacyRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()

    private val zone = ZoneId.of("Asia/Shanghai")
    private val sourceID = UUID.fromString("11111111-1111-4111-8111-111111111111")
    private val studentArchiveID = UUID.fromString("22222222-2222-4222-8222-222222222222")
    private val baseTime = Instant.parse("2026-09-25T10:30:00Z")

    private fun node(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
    private fun await(tag: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun encodeArchive(
        snapshotAt: Instant = baseTime,
        displayName: String = "王小明",
        password: String = "fictional-pass",
    ): ByteArray {
        val frames = ArchiveProjection.frames(
            source = ArchiveSource(
                student = ArchiveStudent(displayName, "male"),
                sessions = listOf(
                    ArchiveSession(
                        completedAtUTC = snapshotAt.minusSeconds(3600),
                        localDate = "2026-09-25",
                        durationMinutes = 45,
                        trainingFocus = listOf("chest"),
                        summary = null,
                        sections = listOf(
                            ArchiveSection(
                                name = null,
                                exercises = listOf(
                                    ArchiveExercise(
                                        identity = null,
                                        kind = "oneOff",
                                        isAssisted = false,
                                        name = "虚构卧推",
                                        catalog = null,
                                        recordMode = "reps",
                                        sets = listOf(ArchiveSet("repetitions", "none", repetitionCount = "8")),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
                bodyMetrics = emptyList(),
            ),
            selection = ArchiveSelection(setOf(ArchiveModule.displayName, ArchiveModule.trainingRecords)),
            identity = ArchiveIdentity(sourceID, studentArchiveID),
            now = snapshotAt,
        )
        return FcpaCodec.encode(frames, password)
    }

    private fun tempDir(): File {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return File(context.cacheDir, "archive-entry-layout-${UUID.randomUUID()}").apply { mkdirs() }
    }

    @After fun cleanupContent() {
        compose.runOnUiThread { compose.activity.setContent {} }
        compose.waitForIdle()
    }

    @Test fun firstLaunchChoiceHasTwoFullWidthOptionsAndPickerCancelLeavesNoError() {
        var choseCoach = 0
        var choseImport = 0
        compose.setContent {
            FineCoachTheme {
                FirstLaunchChoiceScreen(
                    onChooseCoach = { choseCoach++ },
                    onChooseImport = { choseImport++ },
                )
            }
        }
        node("first-launch-coach").assertIsDisplayed().assertHasClickAction()
        node("first-launch-import").assertIsDisplayed().assertHasClickAction()
        assertEquals(node("first-launch-content").getUnclippedBoundsInRoot().width, node("first-launch-coach").getUnclippedBoundsInRoot().width)
        assertEquals(node("first-launch-content").getUnclippedBoundsInRoot().width, node("first-launch-import").getUnclippedBoundsInRoot().width)
        node("first-launch-coach").performClick()
        node("first-launch-import").performClick()
        compose.runOnIdle {
            assertEquals(1, choseCoach)
            assertEquals(1, choseImport)
        }
    }

    @Test fun importPickCancelPasswordRetryAndSummaryAreVisibleAndFullWidth() {
        val dir = tempDir()
        try {
            val store = ArchiveSnapshotStore(dir)
            val validBytes = encodeArchive(password = "fictional-pass")
            val resolver = InstallStateResolver(store, object : CoachInstallProbe {
                override suspend fun read() = CoachInstallSnapshot(onboardingCompleted = false, hasWorkData = false)
            })
            var pickResponse: SelectedArchiveFile? = null
            var fileBytes = validBytes
            val fakeFiles = object : ArchiveImportFiles {
                override suspend fun pick(): SelectedArchiveFile? = pickResponse
                override suspend fun describeExternal(uriString: String) = SelectedArchiveFile(uriString, "FineCoach-档案-20260925-1830.fcarchive")
                override suspend fun read(file: SelectedArchiveFile): ByteArray = fileBytes.copyOf()
            }
            val useCases = ArchiveImportUseCases(store, resolver, fakeFiles)
            val state = ArchiveImportState(useCases)
            var started = 0
            compose.setContent {
                FineCoachTheme {
                    ArchiveImportScreen(
                        state = state,
                        zone = zone,
                        onPickFile = { runBlocking { state.pickFile(fakeFiles) } },
                        onBack = {},
                        onStartViewing = { started++ },
                    )
                }
            }

            // AD-11: SAF OpenDocument cancel stays in place with no error.
            node("archive-import-file").assertIsDisplayed().assertHasClickAction().performClick()
            compose.waitForIdle()
            node("archive-import-failure").assertDoesNotExist()
            compose.onNodeWithText("未选择", useUnmergedTree = true).assertIsDisplayed()

            // Pick a file -> M2-08a formatted filename and full-width controls.
            pickResponse = SelectedArchiveFile("fictional://doc/1", "FineCoach-档案-20260925-1830.fcarchive")
            node("archive-import-file").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("个人训练档案 · 9月25日", useUnmergedTree = true).assertIsDisplayed()
            assertEquals(node("archive-import-content").getUnclippedBoundsInRoot().width, node("archive-import-file").getUnclippedBoundsInRoot().width)
            assertEquals(node("archive-import-content").getUnclippedBoundsInRoot().width, node("archive-import-password").getUnclippedBoundsInRoot().width)
            assertEquals(node("archive-import-content").getUnclippedBoundsInRoot().width, node("archive-import-submit").getUnclippedBoundsInRoot().width)

            // Non-archive magic -> M2-08b rejects as not a valid archive.
            fileBytes = "not-an-archive".toByteArray()
            node("archive-import-password").performTextInput("wrong-pass")
            node("archive-import-submit").performClick()
            await("archive-import-failure")
            compose.onNodeWithText("这不是有效的个人训练档案，没有建立档案。", useUnmergedTree = true).assertIsDisplayed()

            // Wrong password on valid FCPA container -> M2-08b wrong-password failure + visible retry.
            fileBytes = validBytes
            node("archive-import-result-retry").assertIsDisplayed().assertHasClickAction().performClick()
            compose.waitUntil(15_000) {
                compose.onAllNodesWithText("密码错误或文件已损坏，没有建立档案。", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("密码错误或文件已损坏，没有建立档案。", useUnmergedTree = true).assertIsDisplayed()
            node("archive-import-result-retry").assertIsDisplayed().assertHasClickAction()

            // Fix password and tap retry -> M2-10 summary -> Start viewing.
            node("archive-import-password").performTextReplacement("fictional-pass")
            node("archive-import-result-retry").performClick()
            await("archive-summary-start")
            assertEquals(node("archive-summary-content").getUnclippedBoundsInRoot().width, node("archive-summary-start").getUnclippedBoundsInRoot().width)
            node("archive-summary-start").performClick()
            compose.runOnIdle { assertEquals(1, started) }
            assertNotNull(store.load())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun blockedCoachScreenAndReplaceConfirmCancelAreVisibleAndFullWidth() {
        var dismissed = 0
        var showReplace by mutableStateOf(false)
        val dir = tempDir()
        try {
            val store = ArchiveSnapshotStore(dir)
            val olderBytes = encodeArchive(snapshotAt = baseTime, displayName = "旧学员")
            val newerBytes = encodeArchive(snapshotAt = baseTime.plusSeconds(3600), displayName = "新学员")
            val fakeFiles = object : ArchiveImportFiles {
                var picked = SelectedArchiveFile("older", "FineCoach-档案-20260925-1830.fcarchive")
                override suspend fun pick() = picked
                override suspend fun describeExternal(uriString: String) = SelectedArchiveFile(uriString, "FineCoach-档案-20260925-1930.fcarchive")
                override suspend fun read(file: SelectedArchiveFile) = when (file.id) {
                    "older" -> olderBytes.copyOf()
                    "nonArchive" -> "plain-not-archive".toByteArray()
                    else -> newerBytes.copyOf()
                }
            }
            val resolver = InstallStateResolver(store, object : CoachInstallProbe {
                override suspend fun read() = CoachInstallSnapshot(onboardingCompleted = false, hasWorkData = false)
            })
            val useCases = ArchiveImportUseCases(store, resolver, fakeFiles)
            runBlocking { useCases.importArchive(SelectedArchiveFile("older", "old.fcarchive"), "fictional-pass") }

            val replaceState = ArchiveReplaceState(useCases)
            compose.setContent {
                FineCoachTheme {
                    if (!showReplace) {
                        ArchiveImportBlockedScreen(onDismiss = { dismissed++ })
                    } else {
                        ArchiveReplaceScreen(
                            state = replaceState,
                            zone = zone,
                            onPickFile = { runBlocking { replaceState.pickFile(fakeFiles) } },
                            onBack = {},
                        )
                    }
                }
            }
            node("archive-blocked-header-back").assertIsDisplayed().assertHasClickAction().performClick()
            compose.runOnIdle { assertEquals(1, dismissed) }
            node("archive-blocked-acknowledge").assertIsDisplayed().assertHasClickAction()
            assertEquals(node("archive-blocked-content").getUnclippedBoundsInRoot().width, node("archive-blocked-acknowledge").getUnclippedBoundsInRoot().width)
            node("archive-blocked-acknowledge").performClick()
            compose.runOnIdle { assertEquals(2, dismissed) }

            compose.runOnIdle { showReplace = true }
            await("archive-replace-file")
            // M2-19b: older snapshot rejected, retry visible, original snapshot preserved.
            node("archive-replace-file").performClick()
            node("archive-replace-password").performTextInput("fictional-pass")
            node("archive-replace-submit").performClick()
            await("archive-replace-failure")
            compose.onNodeWithText("这份档案不比当前档案新。当前档案没有改变。", useUnmergedTree = true).assertIsDisplayed()
            node("archive-replace-result-retry").assertIsDisplayed().assertHasClickAction().performClick()
            compose.waitUntil(15_000) {
                compose.onAllNodesWithText("这份档案不比当前档案新。当前档案没有改变。", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals("旧学员", store.load()?.student?.displayName)

            // M2-19b: non-archive magic rejected, retry visible, original snapshot preserved.
            fakeFiles.picked = SelectedArchiveFile("nonArchive", "opaque-non-archive")
            node("archive-replace-file").performClick()
            node("archive-replace-submit").performClick()
            compose.waitUntil(15_000) {
                compose.onAllNodesWithText("这不是有效的个人训练档案。当前档案没有改变。", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("这不是有效的个人训练档案。当前档案没有改变。", useUnmergedTree = true).assertIsDisplayed()
            node("archive-replace-result-retry").assertIsDisplayed().assertHasClickAction()
            assertEquals("旧学员", store.load()?.student?.displayName)

            // Retry with strictly newer archive -> M2-19a confirm.
            fakeFiles.picked = SelectedArchiveFile("newer", "FineCoach-档案-20260925-1930.fcarchive")
            node("archive-replace-file").performClick()
            node("archive-replace-submit").performClick()
            await("archive-replace-confirm")
            assertEquals(node("archive-replace-confirm-content").getUnclippedBoundsInRoot().width, node("archive-replace-confirm").getUnclippedBoundsInRoot().width)

            // Back/cancel drops candidate and keeps old snapshot untouched.
            node("archive-replace-confirm-header-back").assertIsDisplayed().performClick()
            await("archive-replace-submit")
            assertEquals("旧学员", store.load()?.student?.displayName)

            // Submit and confirm -> replaces snapshot atomically.
            node("archive-replace-password").performTextInput("fictional-pass")
            node("archive-replace-submit").performClick()
            await("archive-replace-confirm")
            node("archive-replace-confirm").performClick()
            compose.waitUntil(15_000) { replaceState.replaced }
            assertEquals("新学员", store.load()?.student?.displayName)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun actionViewFcarchiveIntentOpensBlockedForCoachAndPrefilledImportForUnselected() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val archiveRoot = ArchiveSnapshotStore.defaultRootDir(context)
        archiveRoot.deleteRecursively()
        context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        S1Runtime.resetForTest()
        try {
            // 1. Unselected install opening .fcarchive via ACTION_VIEW goes straight to prefilled M2-08a.
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse("content://fictional.provider/FineCoach-档案-20260925-1830.fcarchive"))
            val unselectedActivity = Robolectric.buildActivity(MainActivity::class.java, viewIntent).create().get()
            assertNotNull(unselectedActivity.pendingArchiveUri)
            var currentHost by mutableStateOf<MainActivity?>(unselectedActivity)
            compose.setContent {
                key(currentHost) {
                    currentHost?.let { FineCoachTheme { S1Root(it) } }
                }
            }
            await("archive-import-file")
            compose.waitUntil(15_000) {
                compose.onAllNodesWithText("个人训练档案 · 9月25日", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("个人训练档案 · 9月25日", useUnmergedTree = true).assertIsDisplayed()
            compose.runOnIdle { currentHost = null }
            compose.waitForIdle()
            S1Runtime.resetForTest()

            // 2. Opaque content:// URI without suffix is accepted by ACTION_VIEW (magic validation happens at decode).
            val opaqueIntent = Intent(Intent.ACTION_VIEW, Uri.parse("content://fictional.provider/opaque-archive-handle"))
            val opaqueActivity = Robolectric.buildActivity(MainActivity::class.java, opaqueIntent).create().get()
            assertNotNull(opaqueActivity.pendingArchiveUri)

            // 3. Coach install (onboarding completed) opening opaque ACTION_VIEW URI shows M2-09 blocked without reading file.
            val db = FineCoachDatabaseFactory.create(context)
            runBlocking(Dispatchers.IO) { RoomCoachInstallProbe.markOnboardingCompleted(db) }
            db.close()
            val coachActivity = Robolectric.buildActivity(MainActivity::class.java, opaqueIntent).create().get()
            compose.runOnIdle { currentHost = coachActivity }
            await("archive-blocked-acknowledge")
            compose.onNodeWithText("这台设备上已有 Coach 数据", useUnmergedTree = true).assertIsDisplayed()
        } finally {
            compose.runOnUiThread { compose.activity.setContent {} }
            compose.waitForIdle()
            S1Runtime.resetForTest()
            archiveRoot.deleteRecursively()
            context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        }
    }
}

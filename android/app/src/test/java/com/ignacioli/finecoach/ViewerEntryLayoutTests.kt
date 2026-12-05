// fictional-data: synthetic viewer-mode entry, layout, filter, settings and deletion tests.
package com.ignacioli.finecoach

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import com.ignacioli.finecoach.core.archive.ArchiveCatalog
import com.ignacioli.finecoach.core.archive.ArchiveDisplaySettings
import com.ignacioli.finecoach.core.archive.ArchiveExercise
import com.ignacioli.finecoach.core.archive.ArchiveIdentity
import com.ignacioli.finecoach.core.archive.ArchiveMeasurement
import com.ignacioli.finecoach.core.archive.ArchiveMetric
import com.ignacioli.finecoach.core.archive.ArchiveModule
import com.ignacioli.finecoach.core.archive.ArchiveProjection
import com.ignacioli.finecoach.core.archive.ArchiveReadContent
import com.ignacioli.finecoach.core.archive.ArchiveSection
import com.ignacioli.finecoach.core.archive.ArchiveSelection
import com.ignacioli.finecoach.core.archive.ArchiveSession
import com.ignacioli.finecoach.core.archive.ArchiveSet
import com.ignacioli.finecoach.core.archive.ArchiveSnapshot
import com.ignacioli.finecoach.core.archive.ArchiveSnapshotStore
import com.ignacioli.finecoach.core.archive.ArchiveSnapshotStoreReadAdapter
import com.ignacioli.finecoach.core.archive.ArchiveSource
import com.ignacioli.finecoach.core.archive.ArchiveStudent
import com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric
import com.ignacioli.finecoach.designsystem.FcComponentMetrics
import com.ignacioli.finecoach.designsystem.FineCoachTheme
import com.ignacioli.finecoach.features.viewer.ViewerAboutScreen
import com.ignacioli.finecoach.features.viewer.ViewerRoot
import org.robolectric.Robolectric
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-notnight-xhdpi")
class ViewerEntryLayoutTests {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val tempDirs = mutableListOf<File>()
    private val zone = ZoneId.of("Asia/Shanghai")

    @After
    fun cleanup() {
        tempDirs.forEach { it.deleteRecursively() }
        tempDirs.clear()
    }

    private fun node(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
    private fun exists(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun assertFullWidth(containerTag: String, controlTag: String) {
        val parentWidth = node(containerTag).getUnclippedBoundsInRoot().width
        val controlWidth = node(controlTag).getUnclippedBoundsInRoot().width
        assertEquals("Control $controlTag must fill container $containerTag", parentWidth, controlWidth)
    }

    private fun tempStore(snapshot: ArchiveSnapshot): Pair<File, ArchiveSnapshotStore> {
        val dir = Files.createTempDirectory("viewer-ui-test").toFile()
        tempDirs += dir
        val store = ArchiveSnapshotStore(dir)
        store.commit(snapshot)
        return dir to store
    }

    @Test fun staticShortcutColdAndHotEntriesReturnViewerToHomeWithoutChangingArchive() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val archiveRoot = ArchiveSnapshotStore.defaultRootDir(context)
        archiveRoot.deleteRecursively()
        context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        S1Runtime.resetForTest()
        val pages = listOf(com.ignacioli.finecoach.navigation.SystemEntryRoute.Page.today,
            com.ignacioli.finecoach.navigation.SystemEntryRoute.Page.startTraining,
            com.ignacioli.finecoach.navigation.SystemEntryRoute.Page.continueTraining)
        val controller = Robolectric.buildActivity(MainActivity::class.java,
            com.ignacioli.finecoach.navigation.SystemEntryRoute(pages.first()).intent(context)).create()
        try {
            val store = ArchiveSnapshotStore.defaultStore(context)
            val snapshot = createSnapshot(includeExerciseInfo = false)
            store.commit(snapshot)
            val activity = controller.get()
            compose.setContent { FineCoachTheme { S1Root(activity) } }
            compose.waitUntil(15_000) { exists("viewer-home-settings") }
            for (page in pages) {
                node("viewer-home-settings").performClick()
                compose.waitUntil(15_000) { exists("viewer-settings-delete") }
                assertFalse(exists("settings-system-entry-note"))
                compose.runOnIdle { controller.newIntent(com.ignacioli.finecoach.navigation.SystemEntryRoute(page).intent(context)) }
                compose.waitUntil(15_000) { exists("viewer-home-settings") && activity.systemEntryRoute == null }
                node("viewer-home-settings").assertIsDisplayed()
                assertFalse(exists("today-content"))
                assertEquals(snapshot, store.load())
            }
        } finally {
            compose.runOnUiThread { compose.activity.setContent {} }; compose.waitForIdle()
            controller.destroy(); S1Runtime.resetForTest()
            archiveRoot.deleteRecursively()
            context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        }
    }

    @Test
    fun homeHasFiveClickableEntriesUnavailableExerciseRowAndFullWidthRows() {
        val snapshot = createSnapshot(includeExerciseInfo = false)
        val (_, store) = tempStore(snapshot)

        compose.setContent {
            FineCoachTheme {
                ViewerRoot(snapshot = snapshot, store = store, zone = zone)
            }
        }
        compose.waitForIdle()

        node("viewer-home-settings").assertIsDisplayed().assertHasClickAction().assertIsEnabled()
        for (tag in listOf("viewer-home-records", "viewer-home-body", "viewer-home-trends", "viewer-home-about")) {
            node(tag).assertIsDisplayed().assertHasClickAction().assertIsEnabled()
            assertFullWidth("viewer-home-content", tag)
        }
        node("viewer-home-exercises").assertIsDisplayed().assertIsNotEnabled()
        assertFullWidth("viewer-home-content", "viewer-home-exercises")
        compose.onNodeWithText("档案未包含", useUnmergedTree = true).assertIsDisplayed()
        node("viewer-home-banner").assertIsDisplayed()

        // Navigate to About and back
        node("viewer-home-about").performClick()
        compose.waitForIdle()
        node("viewer-about-root").assertIsDisplayed()
        node("viewer-about-back").performClick()
        compose.waitForIdle()
        node("viewer-home-root").assertIsDisplayed()
    }

    @Test
    fun recordsFilterSearchEmptyStateAndSessionDetailBackWork() {
        val snapshotWithoutInfo = createSnapshot(includeExerciseInfo = false)
        val (_, store1) = tempStore(snapshotWithoutInfo)

        compose.setContent {
            FineCoachTheme {
                ViewerRoot(snapshot = snapshotWithoutInfo, store = store1, zone = zone)
            }
        }
        compose.waitForIdle()
        node("viewer-home-records").performClick()
        compose.waitForIdle()

        assertFalse(exists("viewer-records-search"))
        assertFullWidth("viewer-records-content", "viewer-records-row-0")
        node("viewer-records-filter-date").assertIsDisplayed().assertHasClickAction().performClick()
        compose.waitForIdle()
        node("viewer-records-date-7").assertIsDisplayed().performClick()
        compose.waitForIdle()
        node("viewer-records-filter-summary").assertTextContains("近 7 天", substring = true)

        node("viewer-records-filter-focus").assertIsDisplayed().assertHasClickAction().performClick()
        compose.waitForIdle()
        // Toggle calves (index 4), which has 0 matching sessions -> empty state
        node("viewer-records-focus-part-4").performClick()
        node("viewer-records-focus-done").performClick()
        compose.waitForIdle()
        node("viewer-records-empty").assertIsDisplayed().assertTextEquals("没有符合条件的训练记录")

        // Clear filters -> rows reappear
        node("viewer-records-filter-clear").assertIsDisplayed().performClick()
        compose.waitForIdle()
        node("viewer-records-row-0").assertIsDisplayed().performClick()
        compose.waitForIdle()

        // M2-13 placeholder session detail: no body diagram, shows "动作 1" and "只读记录"
        node("viewer-session-root").assertIsDisplayed()
        assertFalse(exists("viewer-session-body"))
        compose.onNodeWithText("动作 1", useUnmergedTree = true).assertIsDisplayed()
        node("viewer-session-readonly").assertIsDisplayed()
        node("viewer-session-back").performClick()
        compose.waitForIdle()
        node("viewer-records-back").performClick()
        compose.waitForIdle()
        node("viewer-home-root").assertIsDisplayed()
    }

    @Test
    fun bodyDataTrendsExercisesAndAboutScreensNavigateAndRespectWidths() {
        val snapshotWithInfo = createSnapshot(includeExerciseInfo = true)
        val (_, store) = tempStore(snapshotWithInfo)

        compose.setContent {
            FineCoachTheme {
                ViewerRoot(snapshot = snapshotWithInfo, store = store, zone = zone)
            }
        }
        compose.waitForIdle()

        // M2-14 body data -> metric history -> back
        node("viewer-home-body").performClick()
        compose.waitForIdle()
        node("viewer-body-unit-summary").assertTextContains("kg / cm", substring = true)
        assertFullWidth("viewer-body-content", "viewer-body-open-m1")
        node("viewer-body-open-m1").performClick()
        compose.waitForIdle()
        node("viewer-metric-root").assertIsDisplayed()
        compose.onNodeWithText("2026-09-25", useUnmergedTree = true).assertIsDisplayed()
        assertFalse(exists("body-delete-m1"))
        node("viewer-metric-back").performClick()
        compose.waitForIdle()
        node("viewer-body-back").performClick()
        compose.waitForIdle()

        // M2-15 trends -> exercise picker & metric switch -> back
        node("viewer-home-trends").performClick()
        compose.waitForIdle()
        assertFullWidth("viewer-trends-content", "viewer-trends-exercise")
        node("viewer-trends-exercise").performClick()
        compose.waitForIdle()
        node("viewer-trends-picker").assertIsDisplayed()
        node("viewer-trends-pick-${ArchiveReadContent.exerciseId("e1").value}").performClick()
        compose.waitForIdle()
        node("viewer-trends-metric-1").performClick()
        compose.waitForIdle()
        node("viewer-trends-metric-2").performClick()
        compose.waitForIdle()
        node("viewer-trends-best-0").performScrollTo().assertIsDisplayed()
        node("viewer-trends-back").performClick()
        compose.waitForIdle()

        // M2-16 exercises -> search, non-clickable rows, empty search -> back
        node("viewer-home-exercises").performClick()
        compose.waitForIdle()
        assertFullWidth("viewer-exercises-content", "viewer-exercises-search")
        assertFullWidth("viewer-exercises-content", "viewer-exercises-row-0")
        node("viewer-exercises-row-0").assertHasNoClickAction()
        node("viewer-exercises-search").performTextInput("不存在的动作")
        compose.waitForIdle()
        node("viewer-exercises-empty").assertIsDisplayed()
        node("viewer-exercises-back").performClick()
        compose.waitForIdle()
    }

    @Test
    fun aboutScreenOpensFixedCreativeCommonsUrl() {
        val snapshot = createSnapshot(includeExerciseInfo = true)
        val content = ArchiveReadContent(snapshot)
        var openedUrl: String? = null
        val handler = object : UriHandler {
            override fun openUri(uri: String) {
                openedUrl = uri
            }
        }

        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                FineCoachTheme {
                    ViewerAboutScreen(content = content, zone = zone, onBack = {})
                }
            }
        }
        compose.waitForIdle()
        node("viewer-about-attribution").assertIsDisplayed()
        node("viewer-about-license-link").assertIsDisplayed().assertHasClickAction().performClick()
        assertEquals("https://creativecommons.org/licenses/by-sa/", openedUrl)
    }

    @Test
    fun settingsPersistsSwitchesAndDeleteDialogCancelAndConfirmWork() {
        val snapshot = createSnapshot(includeExerciseInfo = true)
        val (dir, store) = tempStore(snapshot)
        var importNewerClicks = 0
        var deletedCallbacks = 0

        compose.setContent {
            FineCoachTheme {
                ViewerRoot(
                    snapshot = snapshot,
                    store = store,
                    zone = zone,
                    onImportNewer = { importNewerClicks++ },
                    onDeleted = { deletedCallbacks++ },
                )
            }
        }
        compose.waitForIdle()
        node("viewer-home-settings").performClick()
        compose.waitForIdle()

        assertFullWidth("viewer-settings-content", "viewer-settings-weight-row")
        assertFullWidth("viewer-settings-content", "viewer-settings-length-row")
        assertFullWidth("viewer-settings-content", "viewer-settings-density-row")
        assertFullWidth("viewer-settings-content", "viewer-settings-import-newer")
        assertFullWidth("viewer-settings-content", "viewer-settings-delete")

        node("viewer-settings-weight-1").performClick()
        node("viewer-settings-length-1").performClick()
        node("viewer-settings-density-1").performClick()
        compose.waitForIdle()
        assertEquals(ArchiveDisplaySettings("lb", "in", "compact"), store.readDisplaySettings())

        node("viewer-settings-import-newer").performClick()
        assertEquals(1, importNewerClicks)

        // Cancel delete keeps snapshot and settings
        node("viewer-settings-delete").performClick()
        compose.waitForIdle()
        node("viewer-delete-confirm-card").assertIsDisplayed()
        node("viewer-delete-confirm-cancel").performClick()
        compose.waitForIdle()
        assertNotNull(store.load())
        assertTrue(File(dir, "display-settings.json").exists())
        assertEquals(0, deletedCallbacks)

        // Confirm delete clears snapshot & settings and triggers onDeleted
        node("viewer-settings-delete").performClick()
        compose.waitForIdle()
        node("viewer-delete-confirm-accept").performClick()
        compose.waitUntil(5_000) { deletedCallbacks == 1 }
        assertNull(store.load())
        assertFalse(File(dir, "display-settings.json").exists())
    }

    @Test
    fun rootDeleteConfirmationReturnsToFirstLaunchChoiceScreen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val archiveRoot = ArchiveSnapshotStore.defaultRootDir(context)
        archiveRoot.deleteRecursively()
        context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        S1Runtime.resetForTest()
        try {
            val store = ArchiveSnapshotStore.defaultStore(context)
            store.commit(createSnapshot(includeExerciseInfo = false))
            val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
            compose.setContent {
                FineCoachTheme { S1Root(activity) }
            }
            compose.waitUntil(15_000) { exists("viewer-home-settings") }
            node("viewer-home-settings").performClick()
            compose.waitUntil(5_000) { exists("viewer-settings-delete") }
            node("viewer-settings-delete").performClick()
            compose.waitUntil(5_000) { exists("viewer-delete-confirm-accept") }
            node("viewer-delete-confirm-accept").performClick()
            compose.waitUntil(15_000) { exists("first-launch-coach") && exists("first-launch-import") }
            node("first-launch-coach").assertIsDisplayed()
            node("first-launch-import").assertIsDisplayed()
            assertNull(store.load())
        } finally {
            compose.runOnUiThread { compose.activity.setContent {} }
            compose.waitForIdle()
            S1Runtime.resetForTest()
            archiveRoot.deleteRecursively()
            context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        }
    }

    @Test
    fun viewerRecordsAndExercisesSwitchListDensityFromSettings() {
        val snapshot = createCompactTestSnapshot()
        val (_, store) = tempStore(snapshot)

        compose.setContent {
            FineCoachTheme {
                ViewerRoot(snapshot = snapshot, store = store, zone = zone)
            }
        }
        compose.waitForIdle()

        // Default standard density
        node("viewer-home-records").performClick()
        compose.waitForIdle()
        val standardRecordHeight = node("viewer-records-row-0").getUnclippedBoundsInRoot().height
        assertTrue("Expected standard record row >= 52dp, got $standardRecordHeight", standardRecordHeight >= FcComponentMetrics.row)
        node("viewer-records-back").performClick()
        compose.waitForIdle()

        node("viewer-home-exercises").performClick()
        compose.waitForIdle()
        assertEquals(FcComponentMetrics.row, node("viewer-exercises-row-0").getUnclippedBoundsInRoot().height)
        node("viewer-exercises-back").performClick()
        compose.waitForIdle()

        // Switch display settings to compact
        node("viewer-home-settings").performClick()
        compose.waitForIdle()
        node("viewer-settings-density-1").performClick()
        compose.waitForIdle()
        assertEquals("compact", store.readDisplaySettings().density)
        node("viewer-settings-back").performClick()
        compose.waitForIdle()

        // Verify compact row density propagation from display-settings.json on both pages
        node("viewer-home-records").performClick()
        compose.waitForIdle()
        val compactRecordHeight = node("viewer-records-row-0").getUnclippedBoundsInRoot().height
        assertTrue("Expected compact record row >= 44dp, got $compactRecordHeight", compactRecordHeight >= FcComponentMetrics.compactRow)
        node("viewer-records-back").performClick()
        compose.waitForIdle()

        node("viewer-home-exercises").performClick()
        compose.waitForIdle()
        val compactExerciseHeight = node("viewer-exercises-row-0").getUnclippedBoundsInRoot().height
        assertTrue("Expected compact exercise row < 52dp, got $compactExerciseHeight", compactExerciseHeight < FcComponentMetrics.row)
        assertTrue("Expected compact exercise row >= 44dp, got $compactExerciseHeight", compactExerciseHeight >= FcComponentMetrics.compactRow)
    }

    private fun createCompactTestSnapshot(): ArchiveSnapshot {
        val snapshotAt = Instant.parse("2026-09-25T10:30:00Z")
        val source = ArchiveSource(
            student = ArchiveStudent("", "male"),
            sessions = listOf(
                ArchiveSession(
                    completedAtUTC = Instant.parse("2026-09-25T09:00:00Z"),
                    localDate = "2026-09-25",
                    durationMinutes = 45,
                    trainingFocus = emptyList(),
                    summary = null,
                    sections = listOf(
                        ArchiveSection(
                            name = null,
                            exercises = listOf(
                                ArchiveExercise(
                                    identity = "ex-squat",
                                    kind = "builtIn",
                                    isAssisted = false,
                                    name = "虚构深蹲",
                                    catalog = ArchiveCatalog(
                                        primaryMuscles = emptyList(),
                                        secondaryMuscles = emptyList(),
                                        equipment = "",
                                        sourceName = "wger.de",
                                        licenseName = "CC-BY-SA-3.0",
                                        licenseText = "Creative Commons Attribution-ShareAlike 3.0 Unported.",
                                    ),
                                    recordMode = "weightReps",
                                    sets = listOf(ArchiveSet("kilograms", "none", weightValue = "80", repetitionCount = "8")),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            bodyMetrics = emptyList(),
        )
        val frames = ArchiveProjection.frames(
            source = source,
            selection = ArchiveSelection(selected = setOf(ArchiveModule.trainingRecords, ArchiveModule.exerciseInfo)),
            identity = ArchiveIdentity(
                UUID.fromString("11111111-1111-4111-8111-111111111111"),
                UUID.fromString("22222222-2222-4222-8222-222222222222"),
            ),
            now = snapshotAt,
        )
        return ArchiveSnapshot.fromFrames(frames)
    }

    private fun createSnapshot(includeExerciseInfo: Boolean): ArchiveSnapshot {
        val snapshotAt = Instant.parse("2026-09-25T10:30:00Z")
        val source = ArchiveSource(
            student = ArchiveStudent("", "male"),
            sessions = listOf(
                ArchiveSession(
                    completedAtUTC = Instant.parse("2026-09-10T09:00:00Z"),
                    localDate = "2026-09-10",
                    durationMinutes = 45,
                    trainingFocus = listOf("thighs"),
                    summary = null,
                    sections = listOf(
                        ArchiveSection(
                            name = null,
                            exercises = listOf(
                                ArchiveExercise(
                                    identity = "ex-squat",
                                    kind = "builtIn",
                                    isAssisted = false,
                                    name = "杠铃深蹲",
                                    catalog = ArchiveCatalog(
                                        primaryMuscles = listOf("大腿"),
                                        secondaryMuscles = listOf("臀", "核心"),
                                        equipment = "杠铃",
                                        sourceName = "wger.de",
                                        licenseName = "CC-BY-SA-3.0",
                                        licenseText = "Creative Commons Attribution-ShareAlike 3.0 Unported.",
                                    ),
                                    recordMode = "weightReps",
                                    sets = listOf(
                                        ArchiveSet("kilograms", "none", weightValue = "70", repetitionCount = "10"),
                                        ArchiveSet("kilograms", "none", weightValue = "80", repetitionCount = "8"),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
                ArchiveSession(
                    completedAtUTC = Instant.parse("2026-09-22T09:00:00Z"),
                    localDate = "2026-09-22",
                    durationMinutes = 52,
                    trainingFocus = listOf("thighs"),
                    summary = null,
                    sections = listOf(
                        ArchiveSection(
                            name = null,
                            exercises = listOf(
                                ArchiveExercise(
                                    identity = "ex-squat",
                                    kind = "builtIn",
                                    isAssisted = false,
                                    name = "杠铃深蹲",
                                    catalog = ArchiveCatalog(
                                        primaryMuscles = listOf("大腿"),
                                        secondaryMuscles = listOf("臀", "核心"),
                                        equipment = "杠铃",
                                        sourceName = "wger.de",
                                        licenseName = "CC-BY-SA-3.0",
                                        licenseText = "Creative Commons Attribution-ShareAlike 3.0 Unported.",
                                    ),
                                    recordMode = "weightReps",
                                    sets = listOf(ArchiveSet("kilograms", "none", weightValue = "85", repetitionCount = "8")),
                                ),
                            ),
                        ),
                    ),
                ),
                ArchiveSession(
                    completedAtUTC = Instant.parse("2026-09-25T09:00:00Z"),
                    localDate = "2026-09-25",
                    durationMinutes = 58,
                    trainingFocus = listOf("thighs", "glutes"),
                    summary = "虚构课后总结",
                    sections = listOf(
                        ArchiveSection(
                            name = null,
                            exercises = listOf(
                                ArchiveExercise(
                                    identity = "ex-squat",
                                    kind = "builtIn",
                                    isAssisted = false,
                                    name = "杠铃深蹲",
                                    catalog = ArchiveCatalog(
                                        primaryMuscles = listOf("大腿"),
                                        secondaryMuscles = listOf("臀", "核心"),
                                        equipment = "杠铃",
                                        sourceName = "wger.de",
                                        licenseName = "CC-BY-SA-3.0",
                                        licenseText = "Creative Commons Attribution-ShareAlike 3.0 Unported.",
                                    ),
                                    recordMode = "weightReps",
                                    sets = listOf(ArchiveSet("kilograms", "none", weightValue = "90", repetitionCount = "8")),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            bodyMetrics = listOf(
                ArchiveMetric(
                    identity = BuiltInBodyMetric.weight.id.toString(),
                    kind = BuiltInBodyMetric.weight.name,
                    name = null,
                    unit = null,
                    measurements = listOf(
                        ArchiveMeasurement("2026-09-18", "69.0", "kg"),
                        ArchiveMeasurement("2026-09-25", "68.5", "kg"),
                    ),
                ),
                ArchiveMetric(
                    identity = BuiltInBodyMetric.bodyFatPercent.id.toString(),
                    kind = BuiltInBodyMetric.bodyFatPercent.name,
                    name = null,
                    unit = null,
                    measurements = listOf(ArchiveMeasurement("2026-09-25", "18.2", "%")),
                ),
            ),
        )
        val modules = buildSet {
            add(ArchiveModule.trainingRecords)
            add(ArchiveModule.trends)
            add(ArchiveModule.summaries)
            add(ArchiveModule.bodyData)
            if (includeExerciseInfo) add(ArchiveModule.exerciseInfo)
        }
        val frames = ArchiveProjection.frames(
            source = source,
            selection = ArchiveSelection(selected = modules),
            identity = ArchiveIdentity(
                UUID.fromString("11111111-1111-4111-8111-111111111111"),
                UUID.fromString("22222222-2222-4222-8222-222222222222"),
            ),
            now = snapshotAt,
        )
        return ArchiveSnapshot.fromFrames(frames)
    }
}

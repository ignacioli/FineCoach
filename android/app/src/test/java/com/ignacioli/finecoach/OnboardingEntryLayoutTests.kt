// fictional-data: synthetic coach onboarding entry, layout and install-state tests.
package com.ignacioli.finecoach

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.application.RoomCoachInstallProbe
import com.ignacioli.finecoach.core.archive.ArchiveSnapshotStore
import com.ignacioli.finecoach.core.domain.common.StudentLifecycle
import com.ignacioli.finecoach.core.domain.common.StudentSex
import com.ignacioli.finecoach.designsystem.FineCoachTheme
import com.ignacioli.finecoach.features.onboarding.OnboardingWelcomeScreen
import com.ignacioli.finecoach.features.students.StudentTestTags
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import com.ignacioli.finecoach.storage.entity.StudentEntity
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-notnight-xhdpi")
class OnboardingEntryLayoutTests {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun node(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
    private fun exists(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun await(tag: String) { compose.waitUntil(15_000) { exists(tag) } }

    private fun assertFullWidth(containerTag: String, controlTag: String) {
        val parentWidth = node(containerTag).getUnclippedBoundsInRoot().width
        val controlWidth = node(controlTag).getUnclippedBoundsInRoot().width
        assertEquals("Control $controlTag must fill container $containerTag", parentWidth, controlWidth)
    }

    private fun readOnboardingCompleted(context: Context): Boolean {
        val db = FineCoachDatabaseFactory.create(context)
        return try {
            runBlocking(Dispatchers.IO) { RoomCoachInstallProbe(db).read().onboardingCompleted }
        } finally {
            db.close()
        }
    }

    private fun withCleanRoot(block: (Context) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val archiveRoot = ArchiveSnapshotStore.defaultRootDir(context)
        archiveRoot.deleteRecursively()
        context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        S1Runtime.resetForTest()
        try {
            block(context)
        } finally {
            compose.runOnUiThread { compose.activity.setContent {} }
            compose.waitForIdle()
            S1Runtime.resetForTest()
            archiveRoot.deleteRecursively()
            context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        }
    }

    @Test fun staticShortcutColdAndHotEntriesReturnUnselectedInstallToChoice() = withCleanRoot { context ->
        val pages = listOf(com.ignacioli.finecoach.navigation.SystemEntryRoute.Page.today,
            com.ignacioli.finecoach.navigation.SystemEntryRoute.Page.startTraining,
            com.ignacioli.finecoach.navigation.SystemEntryRoute.Page.continueTraining)
        val controller = Robolectric.buildActivity(MainActivity::class.java,
            com.ignacioli.finecoach.navigation.SystemEntryRoute(pages.first()).intent(context)).create()
        try {
            val activity = controller.get()
            compose.setContent { FineCoachTheme { S1Root(activity) } }
            await("first-launch-coach")
            for (page in pages) {
                node("first-launch-coach").performClick()
                await("onboarding-root")
                compose.runOnIdle { controller.newIntent(com.ignacioli.finecoach.navigation.SystemEntryRoute(page).intent(context)) }
                await("first-launch-coach")
                node("first-launch-import").assertIsDisplayed()
                compose.waitUntil(15_000) { activity.systemEntryRoute == null }
                assertFalse(readOnboardingCompleted(context))
            }
        } finally {
            compose.runOnUiThread { compose.activity.setContent {} }; compose.waitForIdle()
            controller.destroy()
        }
    }

    @Test
    fun welcomeScreenButtonsFillWidthAndDataSheetOpensAndDismisses() {
        var backClicks = 0
        var startClicks = 0
        var skipClicks = 0
        compose.setContent {
            FineCoachTheme {
                OnboardingWelcomeScreen(
                    onAddFirstStudent = { startClicks++ },
                    onSkip = { skipClicks++ },
                    onBack = { backClicks++ },
                )
            }
        }
        compose.waitForIdle()
        node("onboarding-back").assertIsDisplayed().assertHasClickAction()
        node("onboarding-title").assertIsDisplayed()
        node("onboarding-lead").assertIsDisplayed()
        node("onboarding-point-offline").assertIsDisplayed()
        node("onboarding-point-local").assertIsDisplayed()
        node("onboarding-point-private").assertIsDisplayed()
        node("onboarding-data-link").assertIsDisplayed().assertHasClickAction()
        node("onboarding-start").assertIsDisplayed().assertHasClickAction()
        node("onboarding-skip").assertIsDisplayed().assertHasClickAction()
        assertFullWidth("onboarding-actions", "onboarding-start")
        assertFullWidth("onboarding-actions", "onboarding-skip")

        node("onboarding-data-link").performClick()
        await("onboarding-sheet")
        node("onboarding-sheet-offline").assertIsDisplayed()
        node("onboarding-sheet-local").assertIsDisplayed()
        node("onboarding-sheet-private").assertIsDisplayed()
        node("onboarding-sheet-operator").assertIsDisplayed()
        node("onboarding-sheet-permission").assertIsDisplayed()
        node("onboarding-sheet-close").assertIsDisplayed().assertHasClickAction().performClick()
        compose.waitUntil(5_000) { !exists("onboarding-sheet") }

        node("onboarding-start").performClick()
        node("onboarding-skip").performClick()
        node("onboarding-back").performClick()
        compose.runOnIdle {
            assertEquals(1, startClicks)
            assertEquals(1, skipClicks)
            assertEquals(1, backClicks)
        }
    }

    @Test
    fun freshInstallChooseCoachShowsWelcomeAndBackDoesNotWriteCompletedFlag() = withCleanRoot { context ->
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        compose.setContent { FineCoachTheme { S1Root(activity) } }
        await("first-launch-coach")
        node("first-launch-coach").performClick()
        await("onboarding-root")
        assertFalse("Choosing Coach in M2-07 must not mark onboarding completed", readOnboardingCompleted(context))

        node("onboarding-back").performClick()
        await("first-launch-coach")
        assertFalse("Backing from W-01b to M2-07 must keep onboarding uncompleted", readOnboardingCompleted(context))
    }

    @Test
    fun welcomeSkipWritesCompletedFlagAndOpensEmptyStudentList() = withCleanRoot { context ->
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        compose.setContent { FineCoachTheme { S1Root(activity) } }
        await("first-launch-coach")
        node("first-launch-coach").performClick()
        await("onboarding-skip")
        node("onboarding-skip").performClick()

        await(StudentTestTags.STUDENT_LIST_ROOT)
        await(StudentTestTags.STUDENT_LIST_EMPTY)
        assertTrue("Skipping onboarding must persist onboarding.completed", readOnboardingCompleted(context))
    }

    @Test
    fun welcomeAddFirstStudentBackReturnsToWelcomeAndSaveCompletesOnboarding() = withCleanRoot { context ->
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        compose.setContent { FineCoachTheme { S1Root(activity) } }
        await("first-launch-coach")
        node("first-launch-coach").performClick()
        await("onboarding-start")

        node("onboarding-start").performClick()
        await(StudentTestTags.EDITOR_ROOT)
        node(StudentTestTags.EDITOR_HEADER_BACK).performClick()
        await("onboarding-root")
        assertFalse("Backing out of first student editor must not complete onboarding", readOnboardingCompleted(context))

        node("onboarding-start").performClick()
        await(StudentTestTags.EDITOR_ROOT)
        node(StudentTestTags.EDITOR_NAME).performTextInput("虚构学员甲")
        node(StudentTestTags.EDITOR_SEX_MALE).performScrollTo().performClick()
        node(StudentTestTags.EDITOR_SAVE).performClick()

        await(StudentTestTags.DETAIL_ROOT)
        assertFalse(exists("onboarding-root"))
        assertTrue("Saving first student must persist onboarding.completed", readOnboardingCompleted(context))
    }

    @Test
    fun existingWorkDataSkipsWelcomeDirectlyToToday() = withCleanRoot { context ->
        val seedDb = FineCoachDatabaseFactory.create(context)
        try {
            val fixed = Instant.parse("2026-09-25T10:30:00Z")
            runBlocking(Dispatchers.IO) {
                seedDb.s1Dao().insert(
                    StudentEntity(
                        id = UUID.fromString("11111111-1111-4111-8111-111111111111"),
                        displayName = "虚构老学员",
                        sex = StudentSex.undisclosed,
                        trainingGoal = null,
                        injuryNotes = null,
                        privateCoachNote = null,
                        phone = null,
                        wechatID = null,
                        lifecycle = StudentLifecycle.active,
                        createdAtUTC = fixed,
                        updatedAtUTC = fixed,
                    ),
                )
            }
        } finally {
            seedDb.close()
        }
        assertFalse(readOnboardingCompleted(context))

        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        compose.setContent { FineCoachTheme { S1Root(activity) } }
        await("today-content")
        assertFalse(exists("first-launch-coach"))
        assertFalse(exists("onboarding-root"))
    }
}

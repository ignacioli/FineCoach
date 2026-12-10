// fictional-data: synthetic notification states and callback counters only; no personal records.
package com.ignacioli.finecoach

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcComponentMetrics
import com.ignacioli.finecoach.designsystem.FcTypography
import com.ignacioli.finecoach.designsystem.FineCoachTheme
import com.ignacioli.finecoach.features.settings.CoachAboutScreen
import com.ignacioli.finecoach.features.settings.ReminderSettingsState
import com.ignacioli.finecoach.features.settings.ReminderSettingsWithBackup
import com.ignacioli.finecoach.features.settings.openExternalUrl
import java.time.ZoneOffset
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-notnight-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsSystemEntryTests {
    @get:Rule(order = 0) val privacy: org.junit.rules.TestRule = InsightTestPrivacyRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()
    private val note = "小组件显示今天的课程安排，锁屏下不显示学员名。训练中通知会显示当前动作和休息倒计时，不显示学员名。\n" +
        "如需关闭：移除小组件，或在系统通知设置中关闭「训练进行中」。"
    private var callbacks = 0
    private fun node(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
    private fun show(fontScale: Float = 1f, denied: Boolean = false, onAbout: () -> Unit = { callbacks++ }) {
        val state = ReminderSettingsState { if (denied) ReminderSettingsState.Status.denied else ReminderSettingsState.Status.enabled }
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                FineCoachTheme {
                    ReminderSettingsWithBackup(state, { callbacks++ }, onBackup = { callbacks++ }, onAbout = onAbout, onOpenSettings = { callbacks++; true })
                }
            }
        }
        compose.waitUntil(15_000) { state.status != null }
    }
    @After fun cleanup() {
        compose.runOnUiThread { compose.activity.setContent {} }
        compose.waitForIdle()
    }
    private fun layoutOf(tag: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node(tag).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
    @Test fun approvedTwoParagraphNoteIsLastNonInteractiveFullWidthSection() {
        show()
        node("settings-system-entry-title").assertTextEquals("小组件与训练通知").assertHasNoClickAction()
        node("settings-system-entry-note").assertTextEquals(note).assertHasNoClickAction().performScrollTo().assertIsDisplayed()
        compose.assertFullContentWidth("settings-system-entry-note", "settings-content")
        val titleStyle = layoutOf("settings-system-entry-title").layoutInput.style
        assertEquals(FcTypography.sectionLabel.fontSize, titleStyle.fontSize)
        assertEquals(FcTypography.sectionLabel.fontWeight, titleStyle.fontWeight)
        assertEquals(FcColors.textSecondary, titleStyle.color)
        val noteStyle = layoutOf("settings-system-entry-note").layoutInput.style
        val expectedNote = FcTypography.style("callout", 400)
        assertEquals(expectedNote.fontSize, noteStyle.fontSize)
        assertEquals(expectedNote.fontWeight, noteStyle.fontWeight)
        assertEquals(FcColors.textPrimary, noteStyle.color)
        val backup = node("settings-backup").fetchSemanticsNode().boundsInRoot
        val about = node("settings-about").fetchSemanticsNode().boundsInRoot
        val sourceCode = node("settings-source-code").fetchSemanticsNode().boundsInRoot
        val title = node("settings-system-entry-title").fetchSemanticsNode().boundsInRoot
        val body = node("settings-system-entry-note").fetchSemanticsNode().boundsInRoot
        assertTrue(backup.bottom <= about.top)
        assertTrue(about.bottom <= sourceCode.top)
        assertTrue(sourceCode.bottom <= title.top)
        assertTrue(title.bottom <= body.top)
        node("settings-system-entry-note").performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(0, callbacks) }
    }
    @Test fun largeTextNoteStaysFullWidthAndCanScrollToItsEnd() {
        show(fontScale = 2f)
        node("settings-system-entry-note").assertTextEquals(note).performScrollTo()
        compose.assertFullContentWidth("settings-system-entry-note", "settings-content")
        val scroll = node("settings-content")
        scroll.performScrollToNode(hasTestTag("settings-system-entry-note"))
        scroll.performTouchInput { swipeUp() }
        compose.waitForIdle()
        val parent = scroll.getUnclippedBoundsInRoot()
        val noteBounds = node("settings-system-entry-note").getUnclippedBoundsInRoot()
        assertTrue(noteBounds.bottom <= parent.bottom)
        node("settings-system-entry-note").assertHasNoClickAction()
        compose.runOnIdle { assertEquals(0, callbacks) }
    }
    @Test fun deniedNotificationStateRetainsSameExplanationWithoutRequestingPermission() {
        show(denied = true)
        node("settings-system-entry-note").assertTextEquals(note).assertHasNoClickAction().performScrollTo()
        compose.assertFullContentWidth("settings-system-entry-note", "settings-content")
        compose.runOnIdle { assertEquals(0, callbacks) }
    }

    @Test fun aboutAndSourceCodeRowsAreVisibleClickableFullWidthAndOpenExternalLinkSafely() {
        var aboutClicks = 0
        val openedUrls = mutableListOf<String>()
        val handler = object : UriHandler {
            override fun openUri(uri: String) {
                openedUrls += uri
            }
        }
        val state = ReminderSettingsState { ReminderSettingsState.Status.enabled }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                FineCoachTheme {
                    ReminderSettingsWithBackup(
                        state = state,
                        onBack = {},
                        onBackup = {},
                        onAbout = { aboutClicks++ },
                        onOpenSettings = { true },
                    )
                }
            }
        }
        compose.waitUntil(15_000) { state.status != null }

        val expectedVersion = "版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        compose.onNodeWithTag("settings-about").assertIsDisplayed().assertIsEnabled().assertHasClickAction()
            .assertTextContains("关于", substring = true)
            .assertTextContains(expectedVersion, substring = true)
            .assertHeightIsEqualTo(FcComponentMetrics.hub)
        compose.assertFullContentWidth("settings-about", "settings-content")
        node("settings-about").performClick()
        compose.runOnIdle { assertEquals(1, aboutClicks) }

        compose.onNodeWithTag("settings-source-code").assertIsDisplayed().assertIsEnabled().assertHasClickAction()
            .assertTextContains("源代码", substring = true)
            .assertTextContains("github.com/ignacioli/FineCoach", substring = true)
            .assertHeightIsEqualTo(FcComponentMetrics.hub)
        compose.assertFullContentWidth("settings-source-code", "settings-content")
        node("settings-source-code").performClick()
        compose.runOnIdle { assertEquals(listOf("https://github.com/ignacioli/FineCoach"), openedUrls) }

        assertFalse(openExternalUrl(object : UriHandler {
            override fun openUri(uri: String) = throw ActivityNotFoundException("no browser")
        }, "https://github.com/ignacioli/FineCoach"))
        assertFalse(openExternalUrl(object : UriHandler {
            override fun openUri(uri: String) = throw SecurityException("blocked")
        }, "https://github.com/ignacioli/FineCoach"))
    }

    @Test fun coachAboutScreenRendersVersionSourcesFontsAndFullWidthExternalLinks() {
        val openedUrls = mutableListOf<String>()
        var backClicks = 0
        val handler = object : UriHandler {
            override fun openUri(uri: String) {
                openedUrls += uri
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                FineCoachTheme {
                    CoachAboutScreen(onBack = { backClicks++ })
                }
            }
        }
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("about-source-wger.de", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

        val expectedVersion = "版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        compose.onNodeWithTag("about-version").assertIsDisplayed().assertTextContains(expectedVersion, substring = true)
        compose.assertFullContentWidth("about-version", "about-content")
        compose.onNodeWithTag("about-source-wger.de").assertIsDisplayed().assertHasNoClickAction()
            .assertTextContains("CC BY-SA", substring = true)
        compose.assertFullContentWidth("about-source-wger.de", "about-content")
        node("about-source-free-exercise-db").performScrollTo().assertIsDisplayed().assertHasNoClickAction()
        node("about-translation").performScrollTo().assertIsDisplayed()

        val linkExpectations = listOf(
            "about-provenance" to "https://github.com/ignacioli/FineCoach/blob/main/android/app/src/main/assets/exercises/provenance.json",
            "about-cc-by-sa-4" to "https://creativecommons.org/licenses/by-sa/4.0/",
            "about-cc-by-sa-3" to "https://creativecommons.org/licenses/by-sa/3.0/",
        )
        linkExpectations.forEach { (tag, url) ->
            node(tag).performScrollTo().assertIsDisplayed().assertIsEnabled().assertHasClickAction()
                .assertHeightIsEqualTo(FcComponentMetrics.hub)
            compose.assertFullContentWidth(tag, "about-content")
            node(tag).performClick()
        }
        compose.runOnIdle { assertEquals(linkExpectations.map { it.second }, openedUrls) }

        compose.onNodeWithTag("about-font").performScrollTo().assertIsDisplayed().assertHasNoClickAction()
            .assertTextContains("Noto Sans SC · SIL Open Font License 1.1", substring = true)
        compose.assertFullContentWidth("about-font", "about-content")

        node("about-back").assertIsDisplayed().assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals(1, backClicks) }
    }

    @Test fun coachAboutScreenShowsFallbackMessageWhenCatalogLoadFails() {
        compose.setContent {
            FineCoachTheme {
                CoachAboutScreen(onBack = {}, loadSources = { error("missing catalog") })
            }
        }
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("about-sources-unavailable", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        node("about-sources-unavailable").assertIsDisplayed().assertTextEquals("动作资料来源暂不可用")
        node("about-provenance").performScrollTo().assertIsDisplayed().assertHasClickAction()
        node("about-font").performScrollTo().assertIsDisplayed()
    }

    @Test fun s1AppNavigatesToCoachAboutAndBackAndResetsOnExternalNavigation() {
        val fixture = T008Fixture()
        S1Runtime.resetForTest()
        try {
            lateinit var graph: S1AppGraph
            fixture.test {
                graph = S1AppGraph(
                    fixture.db,
                    fixture.clock,
                    fixture.ids,
                    fixture.generation,
                    ApplicationProvider.getApplicationContext<Context>(),
                    ZoneOffset.UTC,
                )
            }
            val revision = mutableStateOf(0)
            val restoration = StateRestorationTester(compose)
            fun await(tag: String) = compose.waitUntil(15_000) {
                compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            restoration.setContent { FineCoachTheme { S1App(graph, appointmentNotificationRevision = revision.value) } }
            await("today-settings")
            node("today-settings").performClick()
            await("settings-about")
            node("settings-about").performClick()
            await("about-root")
            restoration.emulateSavedInstanceStateRestore()
            await("about-root")
            node("about-back").performClick()
            await("settings-about")
            node("settings-about").performClick()
            await("about-root")
            compose.runOnIdle { revision.value++ }
            await("today-settings")
            node("about-root").assertDoesNotExist()
            node("today-settings").performClick()
            await("settings-about")
            node("settings-about").assertIsDisplayed()
            node("about-root").assertDoesNotExist()
        } finally {
            compose.runOnUiThread { compose.activity.setContent {} }
            compose.waitForIdle()
            fixture.close()
            S1Runtime.resetForTest()
        }
    }
}

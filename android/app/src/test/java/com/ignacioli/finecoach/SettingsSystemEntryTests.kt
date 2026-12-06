// fictional-data: synthetic notification states and callback counters only; no personal records.
package com.ignacioli.finecoach

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcTypography
import com.ignacioli.finecoach.designsystem.FineCoachTheme
import com.ignacioli.finecoach.features.settings.ReminderSettingsState
import com.ignacioli.finecoach.features.settings.ReminderSettingsWithBackup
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
    private val note = "添加小组件后，主屏会显示今天的上课时间和学员名；小组件放到锁屏时不显示学员名。训练进行中，锁屏和通知栏会显示当前动作和休息倒计时，不显示学员名；已配对的手表也可能同步显示。\n" +
        "不想显示：不添加小组件；或在系统「设置」→「通知」里找到「精练教练」，关闭「训练进行中」。"
    private var callbacks = 0
    private fun node(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
    private fun show(fontScale: Float = 1f, denied: Boolean = false) {
        val state = ReminderSettingsState { if (denied) ReminderSettingsState.Status.denied else ReminderSettingsState.Status.enabled }
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                FineCoachTheme {
                    ReminderSettingsWithBackup(state, { callbacks++ }, onBackup = { callbacks++ }, onOpenSettings = { callbacks++; true })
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
        val title = node("settings-system-entry-title").fetchSemanticsNode().boundsInRoot
        val body = node("settings-system-entry-note").fetchSemanticsNode().boundsInRoot
        assertTrue(backup.bottom <= title.top); assertTrue(title.bottom <= body.top)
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
}

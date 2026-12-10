// fictional-data: widget fixtures and privacy canaries are invented.
package com.ignacioli.finecoach.widget

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasTestTag
import androidx.glance.testing.unit.assertHasClickAction
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.systementry.WidgetTodayProjection
import com.ignacioli.finecoach.designsystem.FcWidgetTokens
import com.ignacioli.finecoach.navigation.SystemEntryRoute
import java.io.File
import java.time.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-xhdpi")
class TodayWidgetTests {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val now = Instant.parse("2026-12-05T07:00:00Z")
    private val zone = ZoneId.of("Asia/Shanghai")
    private fun projection() = WidgetTodayProjection(now.atZone(zone).toLocalDate(), now,
        (0..3).map { WidgetTodayProjection.Entry(now.plusSeconds(it * 3600L), "虚构学员$it", "opaque-$it") }, 0)
    private fun content(medium: Boolean, names: Boolean, p: WidgetTodayProjection? = projection(), check: androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest.() -> Unit) = runGlanceAppWidgetUnitTest {
        setContext(context); setAppWidgetSize(if (medium) FcWidgetTokens.medium else FcWidgetTokens.small)
        provideComposable { TodayWidgetContent(p, now, zone, names, medium) }
        check()
    }
    @Test fun smallHomeDisplaysNextNameAndTotal() = content(false, true) {
        onNode(hasTestTag("widget-small-background")).assertHasClickAction()
        onNode(hasTextEqualTo("下一节课")).assertExists(); onNode(hasTextEqualTo("15:00")).assertExists()
        onNode(hasTextEqualTo("虚构学员0")).assertExists(); onNode(hasTextEqualTo("今天还有 4 节")).assertExists()
        onNode(hasTextEqualTo("虚构学员1")).assertDoesNotExist()
    }
    @Test fun mediumHomeHasAtMostThreeTimeNameRows() = content(true, true) {
        onNode(hasTestTag("widget-medium-background")).assertHasClickAction()
        (0..2).forEach { onNode(hasTextEqualTo("虚构学员$it")).assertExists() }
        onNode(hasTextEqualTo("虚构学员3")).assertDoesNotExist()
    }
    @Test fun unknownAndLockHostsRemoveNamesInBothSizes() {
        assertTrue(TodayWidget.showsNames(AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN))
        for (category in listOf(null, 0, AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD, 3, 8)) {
            assertFalse(TodayWidget.showsNames(category))
            for (medium in listOf(false, true)) content(medium, TodayWidget.showsNames(category)) {
                (0..3).forEach { onNode(hasTextEqualTo("虚构学员$it")).assertDoesNotExist() }
                onNode(hasTextEqualTo("15:00")).assertExists()
                if (medium) { onNode(hasTextEqualTo("16:00")).assertExists(); onNode(hasTextEqualTo("17:00")).assertExists() }
            }
        }
    }
    @Test fun emptyFinishedPlaceholderAndStaleCopy() {
        for (medium in listOf(false, true)) {
            content(medium, true, null) { onNode(hasTextEqualTo("打开 App 查看今天的课")).assertExists() }
            content(medium, true, projection().copy(entries = emptyList())) { onNode(hasTextEqualTo("今天没有课")).assertExists() }
            content(medium, true, projection().copy(entries = emptyList(), finishedCount = 1)) { onNode(hasTextEqualTo("今天的课都上完了")).assertExists() }
            content(medium, true, projection().copy(localDate = now.atZone(zone).toLocalDate().minusDays(1))) {
                onNode(hasTextEqualTo("打开 App 查看今天的课")).assertExists(); onNode(hasTextEqualTo("虚构学员0")).assertDoesNotExist()
            }
        }
    }
    @Test fun readFailureAndNonCoachStatesFailClosed() = runBlocking {
        val failure = ApplicationResult.Failure(ApplicationError(ApplicationErrorCode.persistenceFailed))
        for (state in InstallState.entries) {
            val p = TodayWidgetData.read(state, now, zone, { failure }, { error("must not read names") })
            assertNull(p)
        }
        assertNull(TodayWidgetData.read(InstallState.COACH, now, zone, { ApplicationResult.Success(emptyList()) }, { failure }))
        for (state in listOf(InstallState.VIEWER, InstallState.UNSELECTED)) {
            assertNull(TodayWidgetData.read(state, now, zone, { error("must not read coach data") }, { error("unused") }))
        }
    }
    @Test fun clickContainsOnlyFixedPageAndRoutesByInstallState() {
        val route = SystemEntryRoute(SystemEntryRoute.Page.today)
        val intent = route.intent(context)
        assertEquals(setOf(SystemEntryRoute.PAGE), intent.extras!!.keySet())
        assertEquals(route, SystemEntryRoute.parse(intent))
        assertEquals("today", route.page.name)
        assertNotNull(route.destination(InstallState.COACH, emptySet()))
        assertNull(route.destination(InstallState.VIEWER, emptySet())); assertNull(route.destination(InstallState.UNSELECTED, emptySet()))
    }
    @Test fun previewAndProviderAreStaticAndPrivacyGuarded() {
        val app = File(System.getProperty("finecoach.storageProjectDirectory"))
        val provider = File(app, "src/main/res/xml/today_widget_info.xml").readText()
        assertTrue(provider.contains("home_screen|keyguard")); assertTrue(provider.contains("horizontal|vertical"))
        val preview = File(app, "src/main/res/layout/today_widget_preview.xml").readText()
        assertTrue(preview.contains("@string/widget_today_next_class"))
        assertTrue(preview.contains("@string/widget_preview_fictional_student"))
        assertTrue(preview.contains("@string/widget_preview_remaining_sample"))
        assertFalse(preview.contains("虚构学员"))
        assertFalse(preview.contains("Room"))
        val previewStudent = context.getString(com.ignacioli.finecoach.R.string.widget_preview_fictional_student)
        assertTrue(previewStudent.contains("虚构"))
        assertTrue(context.getString(com.ignacioli.finecoach.R.string.widget_today_next_class).isNotBlank())
        assertTrue(context.getString(com.ignacioli.finecoach.R.string.widget_preview_remaining_sample).isNotBlank())
        val source = File(app, "src/main/java/com/ignacioli/finecoach/widget/TodayWidget.kt").readText()
        for (forbidden in listOf("injuryNotes", "privateCoachNote", "cancellationReason", "bodyMeasurement", "packageName", "setValues", "Log.", "FileOutputStream")) assertFalse(source.contains(forbidden))
    }
}

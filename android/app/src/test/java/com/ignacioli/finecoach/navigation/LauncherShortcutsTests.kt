// fictional-data: invented opaque Session IDs only; shortcut payloads contain no personal data.
package com.ignacioli.finecoach.navigation

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.MainActivity
import com.ignacioli.finecoach.core.application.InstallState
import com.ignacioli.finecoach.core.domain.common.SessionID
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.w3c.dom.Element

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], qualifiers = "zh-rCN")
class LauncherShortcutsTests {
    private val app = File(requireNotNull(System.getProperty("finecoach.storageProjectDirectory")))
    private val ns = "http://schemas.android.com/apk/res/android"
    private val pages = listOf("today", "startTraining", "continueTraining")
    private val resources = listOf("today", "start_training", "continue_training")
    private val labels = listOf("今日", "开始训练", "继续训练")
    private val enLabels = listOf("Today", "Start Session", "Resume Session")
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val first = SessionID.parse("abcde000-0000-4000-8000-000000000001")
    private val second = SessionID.parse("abcde000-0000-4000-8000-000000000002")
    private fun xml(path: String): Element = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true)
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }.newDocumentBuilder().parse(File(app, "src/main/$path")).documentElement
    private fun Element.attr(name: String) = getAttributeNS(ns, name)
    private fun Element.children() = (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }
    private fun shortcuts() = xml("res/xml/shortcuts.xml").children()
    private fun intent(shortcut: Element): Intent {
        val node = shortcut.children().single()
        return Intent(node.attr("action")).setClassName(node.attr("targetPackage"), node.attr("targetClass")).apply {
            node.children().forEach { putExtra(it.attr("name"), it.attr("value")) }
        }
    }

    @Test fun exactlyThreeOrderedStaticShortcutsHaveApprovedLabelsIconsAndOnlyPageExtras() {
        val strings = xml("res/values/strings.xml").children().associate { it.getAttribute("name") to it.textContent }
        val zhStrings = xml("res/values-zh-rCN/strings.xml").children().associate { it.getAttribute("name") to it.textContent }
        val zhHansStrings = xml("res/values-b+zh+Hans/strings.xml").children().associate { it.getAttribute("name") to it.textContent }
        val entries = shortcuts()
        assertEquals(pages, entries.map { it.attr("shortcutId") })
        entries.forEachIndexed { index, entry ->
            val key = "shortcut_${resources[index]}_title"
            assertEquals("shortcut", entry.tagName)
            assertEquals("true", entry.attr("enabled"))
            assertEquals("@string/$key", entry.attr("shortcutShortLabel"))
            assertEquals("@string/$key", entry.attr("shortcutLongLabel"))
            assertEquals(enLabels[index], strings[key])
            assertEquals(labels[index], zhStrings[key])
            assertEquals(labels[index], zhHansStrings[key])
            assertEquals(labels[index], context.getString(context.resources.getIdentifier(key, "string", context.packageName)))
            assertEquals("@drawable/ic_shortcut_${resources[index]}", entry.attr("icon"))
            val launch = entry.children().single()
            assertEquals("intent", launch.tagName)
            assertEquals(SystemEntryRoute.ACTION, launch.attr("action"))
            assertEquals("com.ignacioli.finecoach", launch.attr("targetPackage"))
            assertEquals(MainActivity::class.java.name, launch.attr("targetClass"))
            val extra = launch.children().single()
            assertEquals("extra", extra.tagName)
            assertEquals(SystemEntryRoute.PAGE, extra.attr("name"))
            assertEquals(pages[index], extra.attr("value"))
            assertEquals(SystemEntryRoute(SystemEntryRoute.Page.valueOf(pages[index])), SystemEntryRoute.parse(intent(entry)))
        }
        val main = xml("AndroidManifest.xml").getElementsByTagName("activity").item(0) as Element
        val metadata = main.children().filter { it.tagName == "meta-data" }
        assertEquals(1, metadata.size)
        assertEquals("android.app.shortcuts", metadata.single().attr("name"))
        assertEquals("@xml/shortcuts", metadata.single().attr("resource"))
    }

    @Test fun threePagesAcrossThreeInstallStatesAndZeroOneMultipleActiveSessions() {
        for (entry in shortcuts()) for (state in InstallState.entries) {
            for (active in listOf(emptySet(), setOf(first), setOf(first, second))) {
                val route = requireNotNull(SystemEntryRoute.parse(intent(entry)))
                val expected = when {
                    state != InstallState.COACH -> null // S1Root retains VIEWER home / UNSELECTED choice.
                    route.page == SystemEntryRoute.Page.continueTraining && active.size == 1 -> S1Routes.activeSession(first)
                    else -> S1Routes.TODAY
                }
                assertEquals("${route.page}/$state/${active.size}", expected, route.destination(state, active))
            }
        }
    }

    @Test fun manifestShortcutsReachMainActivityOnColdAndHotLaunch() {
        for (entry in shortcuts()) {
            val launch = intent(entry)
            val route = SystemEntryRoute.parse(launch)
            val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java, launch).create()
            try {
                assertEquals(route, controller.get().systemEntryRoute)
                controller.get().consumeSystemEntryRoute()
                assertNull(controller.get().systemEntryRoute)
                controller.newIntent(intent(entry))
                assertEquals(route, controller.get().systemEntryRoute)
            } finally { controller.destroy() }
        }
    }

    @Test fun shortcutVectorsHaveFullCircleAndCenteredVerbatimMaterialGlyphs() {
        resources.zip(listOf("calendar_month", "fitness_center", "play_circle")).forEach { (name, symbol) ->
            val vector = xml("res/drawable/ic_shortcut_$name.xml")
            assertEquals("vector", vector.tagName)
            listOf("width", "height").forEach { assertEquals("48dp", vector.attr(it)) }
            listOf("viewportWidth", "viewportHeight").forEach { assertEquals("48", vector.attr(it)) }
            val children = vector.children()
            assertEquals(listOf("path", "group"), children.map { it.tagName })
            assertEquals("#F8F0E3", children[0].attr("fillColor"))
            assertEquals("M24,0 A24,24 0,1 1,24,48 A24,24 0,1 1,24,0 Z", children[0].attr("pathData"))
            val group = children[1]
            assertEquals("12", group.attr("translateX")); assertEquals("36", group.attr("translateY"))
            assertEquals("0.025", group.attr("scaleX")); assertEquals("0.025", group.attr("scaleY"))
            val original = xml("res/drawable/ic_ms_$symbol.xml").children().single().children()
            assertEquals(original.map { it.attr("pathData") }, group.children().map { it.attr("pathData") })
            assertTrue(group.children().all { it.attr("fillColor") == "#2A2822" })
        }
    }

    @Test fun mainSourcesNeverPublishReportOrPinShortcuts() {
        val forbidden = listOf("reportShortcutUsed", "pushDynamicShortcut", "setDynamicShortcuts", "addDynamicShortcuts", "requestPinShortcut")
        File(app, "src/main").walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }.forEach { file ->
            forbidden.forEach { assertFalse("${file.name}: $it", file.readText().contains(it)) }
        }
    }
}

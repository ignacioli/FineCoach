// fictional-data: only static chooser sample data is inspected; no coach records are read.
package com.ignacioli.finecoach.widget

import android.content.Context
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.R
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.w3c.dom.Element

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31, 36], qualifiers = "zh-rCN")
class TodayWidgetLayoutTests {
    private val resources = File(System.getProperty("finecoach.storageProjectDirectory"), "src/main/res")
    private val android = "http://schemas.android.com/apk/res/android"
    // Android RemoteViews API reference, including additions supported since API 31.
    private val allowed = setOf("AdapterViewFlipper", "FrameLayout", "GridLayout", "GridView", "LinearLayout",
        "ListView", "RelativeLayout", "StackView", "ViewFlipper", "AnalogClock", "Button", "Chronometer",
        "ImageButton", "ImageView", "ProgressBar", "TextClock", "TextView", "CheckBox", "RadioButton", "RadioGroup", "Switch")
    private fun parse(file: File) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }.newDocumentBuilder().parse(file)
    private fun layout(attribute: String): File {
        val reference = parse(File(resources, "xml/today_widget_info.xml")).documentElement.getAttributeNS(android, attribute)
        assertTrue("Provider must reference a local layout", reference.startsWith("@layout/today_widget_"))
        return File(resources, "layout/${reference.removePrefix("@layout/")}.xml")
    }
    @Test fun providerLayoutsUseOnlyRemoteViewsClasses() {
        for (attribute in listOf("initialLayout", "previewLayout")) {
            val elements = parse(layout(attribute)).getElementsByTagName("*")
            assertTrue(elements.length > 0)
            for (index in 0 until elements.length) {
                val tag = (elements.item(index) as Element).tagName.removePrefix("android.widget.")
                assertTrue("Provider layout contains an unsupported RemoteViews class", tag in allowed)
            }
        }
    }
    @Test fun initialLayoutHasOnlyBrandBackgroundAndNoSampleContent() {
        val initial = layout("initialLayout")
        assertNotEquals(initial, layout("previewLayout"))
        val root = parse(initial).documentElement
        assertEquals("@drawable/today_widget_background", root.getAttributeNS(android, "background"))
        assertEquals(1, parse(initial).getElementsByTagName("*").length)
        assertFalse(root.hasAttributeNS(android, "text"))
        assertFalse(root.hasAttributeNS(android, "contentDescription"))
    }
    @Test fun providerLayoutsInflateAsRemoteViews() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.resources.getXml(R.xml.today_widget_info).use { provider ->
            while (provider.eventType != org.xmlpull.v1.XmlPullParser.START_TAG) {
                check(provider.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT)
            }
            for (attribute in listOf("initialLayout", "previewLayout")) {
                val id = provider.getAttributeResourceValue(android, attribute, 0)
                assertTrue(id != 0)
                assertNotNull(RemoteViews(context.packageName, id).apply(context, FrameLayout(context)))
            }
        }
    }
}

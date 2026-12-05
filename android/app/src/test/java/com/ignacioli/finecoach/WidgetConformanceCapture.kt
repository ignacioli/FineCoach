// fictional-data: approved AD-05 fictional names and schedules; no real records are read.
package com.ignacioli.finecoach

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.systementry.WidgetTodayProjection
import com.ignacioli.finecoach.designsystem.FcWidgetTokens
import com.ignacioli.finecoach.widget.TodayWidgetContent
import java.awt.image.BufferedImage
import java.io.File
import java.security.MessageDigest
import java.time.*
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*

@OptIn(androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi::class)
internal object WidgetConformanceCapture {
    fun verify(medium: Boolean) = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = File(System.getProperty("finecoach.storageProjectDirectory"))
        val screen = "AD-05-widget-${if (medium) "medium" else "small"}"
        val prefix = "widget-${if (medium) "medium" else "small"}"
        val out = File(app, "build/outputs/conformance/$screen").apply { mkdirs() }
        val evidence = File(app.parentFile, ".evidence/s5/t033/$screen").apply { mkdirs() }
        val now = Instant.parse("2026-12-05T06:00:00Z"); val zone = ZoneId.of("Asia/Shanghai")
        val entries = listOf("15:00" to "张伟", "17:30" to "李娜", "19:00" to "赵强").mapIndexed { i, (time, name) ->
            WidgetTodayProjection.Entry(LocalDate.parse("2026-12-05").atTime(LocalTime.parse(time)).atZone(zone).toInstant(), name, "opaque-$i")
        }
        val projection = WidgetTodayProjection(now.atZone(zone).toLocalDate(), now, entries, 0)
        val size = if (medium) FcWidgetTokens.medium else FcWidgetTokens.small
        val width = (size.width.value * 2).toInt(); val height = (size.height.value * 2).toInt()
        suspend fun render(run: Int): JSONArray {
            val composed = GlanceRemoteViews().compose(context, size) { TodayWidgetContent(projection, now, zone, true, medium) }
            val controller = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup()
            try {
                val activity = controller.get()
                val view = composed.remoteViews.apply(activity, FrameLayout(activity))
                activity.setContentView(view)
                view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, width, height)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(bitmap))
                File(out, "$screen.run$run.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                val observed = JSONArray(); var nextId = 0; var divider = 0
                fun walk(v: View, x: Int, y: Int, ancestors: List<String>) {
                    val id = ++nextId
                    val text = (v as? TextView)?.text?.toString().orEmpty()
                    // RemoteViews does not retain Glance testTag; map measured native roles/text, never target coordinates.
                    val tag = when {
                        id == 1 -> "$prefix-background"
                        v !is TextView && v.height == 2 && v.width > 2 -> "$prefix-divider-${++divider}"
                        text == "下一节课" -> "$prefix-label"
                        text.startsWith("今天还有") -> "$prefix-count"
                        text in entries.map { it.studentDisplayName } -> if (medium) "$prefix-student-${entries.indexOfFirst { it.studentDisplayName == text } + 1}" else "$prefix-student"
                        text in listOf("15:00", "17:30", "19:00") -> if (medium) "$prefix-time-${listOf("15:00", "17:30", "19:00").indexOf(text) + 1}" else "$prefix-time"
                        else -> ""
                    }
                    val node = JSONObject().put("id", id).put("tag", tag).put("text", text)
                        .put("x", x / 2.0).put("y", y / 2.0).put("w", v.width / 2.0).put("h", v.height / 2.0)
                        .put("viewClass", v.javaClass.name).put("scrollAncestors", JSONArray()).put("ancestors", JSONArray(ancestors))
                        .put("attached", v.isAttachedToWindow).put("placed", v.isLaidOut && v.visibility == View.VISIBLE)
                        .put("hex", if (v is TextView) "#%06x".format(v.currentTextColor and 0xffffff) else JSONObject.NULL)
                        .put("alpha", v.alpha.toDouble()).put("textAlign", "Start").put("clickable", v.isClickable)
                    node.put("unclipped", JSONObject(node.toString())); observed.put(node)
                    if (v is ViewGroup) for (i in 0 until v.childCount) {
                        val child = v.getChildAt(i); walk(child, x + child.left - v.scrollX, y + child.top - v.scrollY, ancestors + tag)
                    }
                }
                walk(view, 0, 0, emptyList())
                observed.put(JSONObject(observed.getJSONObject(0).toString()).put("id", nextId + 1).put("tag", "platform-content"))
                assertEquals(if (medium) 7 else 4, (0 until observed.length()).count { observed.getJSONObject(it).getString("text").isNotEmpty() })
                val clickTargets = (0 until observed.length()).map { observed.getJSONObject(it) }.filter { it.getBoolean("clickable") }
                assertEquals("one visible widget-wide navigation target", 1, clickTargets.size)
                assertEquals(size.width.value.toDouble(), clickTargets.single().getDouble("w"), 0.0)
                assertEquals(size.height.value.toDouble(), clickTargets.single().getDouble("h"), 0.0)
                File(out, "$screen.run$run.nodes.json").writeText(JSONObject().put("nodes", observed).toString(2))
                return observed
            } finally { controller.pause().stop().destroy() }
        }
        val hashes = mutableListOf<String>()
        var observed = JSONArray()
        for (run in 1..2) {
            observed = render(run)
            hashes += digest(File(out, "$screen.run$run.png"))
        }
        val stable = hashes.distinct().size == 1
        assertTrue("Independent widget renders must match: $hashes", stable)
        File(out, "$screen.run2.png").copyTo(File(out, "$screen.android.png"), overwrite = true)
        assertEquals("Final PNG must match both independent renders", hashes.first(), digest(File(out, "$screen.android.png")))
        val designFile = File(app.parentFile.parentFile, "design/android-differences/screens/$screen.png")
        val design = ImageIO.read(designFile); val actual = ImageIO.read(File(out, "$screen.android.png"))
        assertEquals(design.width, actual.width); assertEquals(design.height, actual.height)
        val difference = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val sheet = BufferedImage(width * 3, height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until height) for (x in 0 until width) {
            val a = design.getRGB(x, y); val b = actual.getRGB(x, y)
            val r = kotlin.math.abs((a shr 16 and 255) - (b shr 16 and 255))
            val g = kotlin.math.abs((a shr 8 and 255) - (b shr 8 and 255))
            val bl = kotlin.math.abs((a and 255) - (b and 255))
            difference.setRGB(x, y, (255 shl 24) or (r shl 16) or (g shl 8) or bl)
            sheet.setRGB(x, y, a); sheet.setRGB(x + width, y, b); sheet.setRGB(x + width * 2, y, difference.getRGB(x, y))
        }
        ImageIO.write(difference, "png", File(evidence, "$screen.difference.png"))
        ImageIO.write(sheet, "png", File(evidence, "$screen.side-by-side.png"))
        File(out, "$screen.android.png").copyTo(File(evidence, "$screen.android.png"), overwrite = true)
        designFile.copyTo(File(evidence, "$screen.design.png"), overwrite = true)
        File(out, "$screen.nodes.json").writeText(JSONObject().put("nodes", observed).toString(2))
        val report = ConformanceComparison.run(app.parentFile, out, observed, emptyMap(), screen, "design/android-differences/screens/$screen.png")
        report.put("stability", JSONObject().put("renderCount", 2).put("sha256", JSONArray(hashes)).put("stable", stable))
        ConformanceComparison.writeReports(out, report)
        File(evidence, "conformance-report.json").writeText(report.toString(2))
        val proposal = JSONObject().put("screen", screen).put("task", if (medium) "p4WidgetMediumConformance" else "p4WidgetSmallConformance")
            .put("status", "PENDING_OWNER_APPROVAL").put("designSha256", digest(designFile)).put("androidSha256", digest(File(out, "$screen.android.png")))
            .put("failed", report.getInt("failed")).put("missing", report.getInt("missing"))
        proposal.put("proposedEntry", JSONObject().put("id", screen).put("png", "$screen.png")
            .put("sha256", digest(File(out, "$screen.android.png"))).put("approvedAt", JSONObject.NULL).put("decision", JSONObject.NULL))
        File(evidence, "suggested-manifest-entry.json").writeText(proposal.toString(2))
        println("$screen total=${report.getInt("total")} failed=${report.getInt("failed")} MISSING=${report.getInt("missing")}")
        assertEquals("conformance MISSING", 0, report.getInt("missing"))
        assertEquals("conformance failed; inspect classification in evidence", 0, report.getInt("failed"))
    }
    private fun digest(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
}

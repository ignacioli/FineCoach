// fictional-data: fixed fictional archive snapshot matching M2-11 board fixture.
package com.ignacioli.finecoach

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ignacioli.finecoach.core.archive.ArchiveCatalog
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
import com.ignacioli.finecoach.core.archive.ArchiveSource
import com.ignacioli.finecoach.core.archive.ArchiveStudent
import com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FineCoachTheme
import com.ignacioli.finecoach.features.viewer.ViewerHomeScreen
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.imageio.ImageIO
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-notnight-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ViewerHomeConformanceTests {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val sourceIdFor4821: UUID by lazy {
        (0L..100_000L).asSequence()
            .map { UUID(0L, it) }
            .first { ArchiveSnapshot.shortSourceLabel(it) == "4821" }
    }

    private fun boardFixtureContent(): ArchiveReadContent {
        val snapshotAt = Instant.parse("2026-09-25T10:30:00Z")
        val catalogSquat = ArchiveCatalog(
            primaryMuscles = listOf("大腿"),
            secondaryMuscles = listOf("臀", "核心"),
            equipment = "杠铃",
            sourceName = "wger.de",
            licenseName = "CC-BY-SA-3.0",
            licenseText = "Creative Commons Attribution-ShareAlike 3.0 Unported.",
        )
        val sessions = (0 until 24).map { index ->
            val day = LocalDate.of(2026, 9, 25).minusDays((index * 3).toLong())
            ArchiveSession(
                completedAtUTC = snapshotAt.minusSeconds(index * 3L * 86400L + 3600L),
                localDate = day.toString(),
                durationMinutes = 52,
                trainingFocus = listOf("thighs", "glutes"),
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
                                catalog = catalogSquat,
                                recordMode = "weightReps",
                                sets = listOf(ArchiveSet("kilograms", "none", weightValue = "80", repetitionCount = "8")),
                            ),
                        ),
                    ),
                ),
            )
        }
        val frames = ArchiveProjection.frames(
            source = ArchiveSource(
                student = ArchiveStudent("", "male"),
                sessions = sessions,
                bodyMetrics = listOf(
                    ArchiveMetric(
                        identity = BuiltInBodyMetric.weight.id.toString(),
                        kind = BuiltInBodyMetric.weight.name,
                        name = null,
                        unit = null,
                        measurements = listOf(ArchiveMeasurement("2026-09-25", "68.5", "kg")),
                    ),
                    ArchiveMetric(
                        identity = BuiltInBodyMetric.bodyFatPercent.id.toString(),
                        kind = BuiltInBodyMetric.bodyFatPercent.name,
                        name = null,
                        unit = null,
                        measurements = listOf(ArchiveMeasurement("2026-09-25", "18.2", "%")),
                    ),
                ),
            ),
            selection = ArchiveSelection(
                selected = setOf(
                    ArchiveModule.trainingRecords,
                    ArchiveModule.bodyData,
                    ArchiveModule.trends,
                ),
            ),
            identity = ArchiveIdentity(
                studentArchiveID = UUID.fromString("11111111-1111-4111-8111-111111111111"),
                sourceID = sourceIdFor4821,
            ),
            now = snapshotAt,
        )
        return ArchiveReadContent(ArchiveSnapshot.fromFrames(frames))
    }

    private fun render(out: File, content: ArchiveReadContent): JSONArray {
        val zone = ZoneId.of("Asia/Shanghai")
        compose.runOnUiThread {
            compose.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                    FineCoachTheme {
                        Box(
                            Modifier.requiredSize(390.dp, 844.dp)
                                .background(FcColors.surfacePage)
                                .testTag("conformance-viewport"),
                        ) {
                            ViewerHomeScreen(
                                content = content,
                                zone = zone,
                                onRecords = {},
                                onBodyData = {},
                                onTrends = {},
                                onExercises = {},
                                onAbout = {},
                                onSettings = {},
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        val image = compose.onNodeWithTag("conformance-viewport", useUnmergedTree = true).captureToImage().asAndroidBitmap()
        check(image.width == 780 && image.height == 1688)
        File(out, "M2-11-viewer-home-s4.android.png").outputStream().use {
            image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        val all = compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap { root ->
            fun descendants(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::descendants)
            descendants(root)
        }.distinctBy { it.id }
        val nodes = JSONArray()
        for (n in all) {
            val texts = n.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
            val editable = n.config.getOrNull(SemanticsProperties.EditableText)?.text
            val layouts = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val color = layouts.firstOrNull()?.layoutInput?.style?.color
            val argb = if (color != null && color != androidx.compose.ui.graphics.Color.Unspecified) {
                "#%06x".format(color.toArgb() and 0xffffff)
            } else null
            val bounds = n.boundsInRoot
            val unclipped = JSONObject()
                .put("x", n.positionInRoot.x / 2)
                .put("y", n.positionInRoot.y / 2)
                .put("w", n.size.width / 2.0)
                .put("h", n.size.height / 2.0)
            val scrollAncestors = JSONArray()
            generateSequence(n.parent) { it.parent }.filter { it.config.contains(SemanticsActions.ScrollBy) }.forEach { parent ->
                val b = parent.boundsInRoot
                scrollAncestors.put(
                    JSONObject()
                        .put("tag", parent.config.getOrNull(SemanticsProperties.TestTag) ?: "")
                        .put("x", b.left / 2)
                        .put("y", b.top / 2)
                        .put("w", b.width / 2)
                        .put("h", b.height / 2),
                )
            }
            val ancestors = generateSequence(n.parent) { it.parent }
                .mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
                .toList()
            nodes.put(
                JSONObject()
                    .put("id", n.id)
                    .put("tag", n.config.getOrNull(SemanticsProperties.TestTag) ?: "")
                    .put("heading", n.config.contains(SemanticsProperties.Heading))
                    .put("ancestors", JSONArray(ancestors))
                    .put("contentDescriptions", JSONArray(n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()))
                    .put("clickable", n.config.contains(SemanticsActions.OnClick))
                    .put("text", editable ?: texts.joinToString("\n"))
                    .put("placed", n.layoutInfo.isPlaced)
                    .put("attached", n.layoutInfo.isAttached)
                    .put("unclipped", unclipped)
                    .put("scrollAncestors", scrollAncestors)
                    .put("textAlign", layouts.firstOrNull()?.layoutInput?.style?.textAlign?.toString() ?: "Start")
                    .put("hex", argb ?: JSONObject.NULL)
                    .put("alpha", if (color != null && color != androidx.compose.ui.graphics.Color.Unspecified) color.alpha.toDouble() else 1.0)
                    .put("x", bounds.left / 2)
                    .put("y", bounds.top / 2)
                    .put("w", bounds.width / 2)
                    .put("h", bounds.height / 2),
            )
        }
        return nodes
    }

    @Test
    fun viewerHomeConformance() {
        val screen = "M2-11-viewer-home-s4"
        val app = File(System.getProperty("finecoach.storageProjectDirectory"))
        val out = File(app, "build/outputs/conformance/$screen").apply { mkdirs() }
        val content = boardFixtureContent()
        val hashes = mutableListOf<String>()
        var nodes = JSONArray()
        for (run in 1..2) {
            nodes = render(out, content)
            hashes += MessageDigest.getInstance("SHA-256")
                .digest(File(out, "$screen.android.png").readBytes())
                .joinToString("") { "%02x".format(it) }
            compose.mainClock.autoAdvance = true
            compose.runOnUiThread { compose.activity.setContent {} }
            compose.waitForIdle()
        }
        File(out, "$screen.nodes.json").writeText(JSONObject().put("nodes", nodes).toString(2))
        val design = ImageIO.read(File(app.parentFile.parentFile, "design/m2-hifi/screens/$screen.png"))
        val actualImage = ImageIO.read(File(out, "$screen.android.png"))
        check(design.width == actualImage.width && design.height == actualImage.height)
        var different = 0
        for (y in 0 until design.height) for (x in 0 until design.width) {
            val a = design.getRGB(x, y)
            val b = actualImage.getRGB(x, y)
            if (listOf(16, 8, 0).sumOf { kotlin.math.abs(((a shr it) and 255) - ((b shr it) and 255)) } > 24) different++
        }
        File(out, "pixel-difference.json").writeText(
            JSONObject()
                .put("width", design.width)
                .put("height", design.height)
                .put("thresholdRgbSum", 24)
                .put("differentPixels", different)
                .put("percent", different * 100.0 / (design.width * design.height))
                .toString(2),
        )
        val result = ConformanceComparison.run(app.parentFile, out, nodes, emptyMap(), screen, "design/m2-hifi/screens/$screen.png")
        result.put("stability", JSONObject().put("renderCount", 2).put("sha256", JSONArray(hashes)).put("stable", hashes.distinct().size == 1))
        ConformanceComparison.writeReports(out, result)
        val board = JSONObject(File(app.parentFile, "design-assets/conformance/$screen.layers.json").readText()).getJSONArray("layers")
        val observed = result.getJSONArray("elements")
        val proposal = JSONArray()
        for (i in 0 until board.length()) {
            val layer = board.getJSONObject(i)
            val row = (0 until observed.length()).map { observed.getJSONObject(it) }
                .singleOrNull { it.getString("path") == layer.getString("path") }
            val actual = row?.optJSONObject("actual")
            val bounds = actual?.optJSONObject("unclipped") ?: actual
            val delta = JSONObject()
            if (bounds != null) for (key in listOf("x", "y", "w", "h")) delta.put(key, bounds.optDouble(key) - layer.getDouble(key))
            proposal.put(
                JSONObject()
                    .put("path", layer.getString("path"))
                    .put("design", layer)
                    .put("implementation", bounds ?: JSONObject.NULL)
                    .put("delta", delta)
                    .put("status", row?.optString("status") ?: "MISSING")
                    .put("owner", if (row?.optString("status") == "PASS") "PASS" else "BOARD_OR_IMPLEMENTATION_REVIEW"),
            )
        }
        File(out, "proposed-board.json").writeText(
            JSONObject().put("status", "PROPOSAL_ONLY_NO_BASELINE_CHANGE").put("layers", proposal).toString(2),
        )
        Assert.assertEquals("Stable capture", 1, hashes.distinct().size)
        Assert.assertTrue(
            "Viewer home strict: failed=${result.getInt("failed")} missing=${result.getInt("missing")}",
            result.getBoolean("gatePassed"),
        )
    }
}

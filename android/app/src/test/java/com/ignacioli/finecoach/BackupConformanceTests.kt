// fictional-data: fixture executes injected authentication failure without persistent input.
package com.ignacioli.finecoach

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import com.ignacioli.finecoach.designsystem.*
import com.ignacioli.finecoach.features.backup.*
import com.ignacioli.finecoach.platform.files.BackupFiles
import com.ignacioli.finecoach.storage.backup.BackupOperations
import com.ignacioli.finecoach.core.interop.fcbk.*
import java.io.File
import java.security.MessageDigest
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import org.json.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal fun backupFailureFixture(): BackupState = BackupState(object: BackupFiles {
    override suspend fun create(name: String, content: ByteArray) = false
    override suspend fun open() = byteArrayOf(70,67,66,75)
},object: BackupOperations {
    override suspend fun export(password: String) = byteArrayOf()
    override suspend fun restore(content: ByteArray, password: String) { throw FcbkException(FcbkError.AUTHENTICATION_FAILED) }
}).also { state -> runBlocking { state.pick(); state.requestRestore(); state.confirmRestore() } }

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],qualifiers="zh-rCN-w390dp-h900dp-notnight-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackupConformanceTests {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private fun node(tag: String) = compose.onNodeWithTag(tag,useUnmergedTree=true)
    private fun close() {
        compose.mainClock.autoAdvance=true
        compose.runOnUiThread { compose.activity.setContent {} }
        compose.mainClock.advanceTimeByFrame(); compose.waitForIdle()
    }
    private fun render(out: File, screen: String, confirmation: Boolean): JSONArray {
        val state=backupFailureFixture()
        if (confirmation) runBlocking { state.pick(); state.restorePassword="sample42"; state.requestRestore() }
        compose.runOnUiThread { compose.activity.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f,1f)) {
                FineCoachTheme { Box(Modifier.requiredSize(390.dp,900.dp).background(FcColors.surfacePage).testTag("conformance-viewport")) { BackupScreen(state,{}) } }
            }
        } }
        compose.waitForIdle()
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.mainClock.autoAdvance=false; compose.mainClock.advanceTimeBy(1000); compose.waitForIdle()
        val image=node("conformance-viewport").captureToImage().asAndroidBitmap()
        check(image.width==780 && image.height==1800)
        val all = compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap { root ->
            fun descendants(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::descendants)
            descendants(root)
        }.distinctBy { it.id }
        fun buffered(bitmap: android.graphics.Bitmap) = ByteArrayOutputStream().use { bytes ->
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,bytes)
            ImageIO.read(ByteArrayInputStream(bytes.toByteArray()))
        }
        val base=buffered(image)
        val windows=if(confirmation) all.filter { it.config.contains(SemanticsProperties.IsDialog) }.map { dialog ->
            val bitmap=compose.onNode(SemanticsMatcher("actual dialog") { it.id==dialog.id },useUnmergedTree=true).captureToImage().asAndroidBitmap()
            ConformanceCapture.Window(buffered(bitmap),dialog.boundsInWindow.left.toInt(),dialog.boundsInWindow.top.toInt()).also { bitmap.recycle() }
        } else emptyList()
        if(confirmation) check(windows.isNotEmpty()) { "Missing real dialog window" }
        val composed=ConformanceCapture.composite(base,windows)
        ImageIO.write(composed,"png",File(out,"$screen.android.png"))
        val nodes = JSONArray()
        val passwordLayouts = mutableListOf<TextLayoutResult>()
        all.singleOrNull { it.config.getOrNull(SemanticsProperties.TestTag)=="backup-restore-password" }
            ?.config?.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(passwordLayouts)
        for (n in all) {
            val texts = n.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
            val editable = n.config.getOrNull(SemanticsProperties.EditableText)?.text
            val layouts = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val textVisual = n.config.getOrNull(SemanticsProperties.TestTag)=="backup-restore-password-text"
            if(textVisual) layouts.addAll(passwordLayouts)
            val color = layouts.firstOrNull()?.layoutInput?.style?.color
            // Serialize only the actual transformed mask; never retain the password text.
            val masked = layouts.firstOrNull()?.layoutInput?.text?.text?.takeIf { it.isNotEmpty() && it.all { char -> char == '•' } }.orEmpty()
            val argb = if (color != null && color != androidx.compose.ui.graphics.Color.Unspecified) "#%06x".format(color.toArgb() and 0xffffff) else null
            val bounds = n.boundsInRoot
            val unclipped = JSONObject().put("x", n.positionInRoot.x / 2).put("y", n.positionInRoot.y / 2).put("w", n.size.width / 2.0).put("h", n.size.height / 2.0)
            val glyphLayout=if(textVisual) layouts.singleOrNull() else null
            if(textVisual && masked.isNotEmpty()) {
                check(glyphLayout!=null && glyphLayout.lineCount==1) { "Missing measured secure text layout" }
                unclipped.put("w",glyphLayout!!.getLineRight(0)/2.0).put("h",glyphLayout.size.height/2.0)
            }
            val scrollAncestors = JSONArray()
            generateSequence(n.parent) { it.parent }.filter { it.config.contains(SemanticsActions.ScrollBy) }.forEach { parent ->
                val b = parent.boundsInRoot
                scrollAncestors.put(JSONObject().put("tag", parent.config.getOrNull(SemanticsProperties.TestTag) ?: "").put("x", b.left / 2).put("y", b.top / 2).put("w", b.width / 2).put("h", b.height / 2))
            }
            val ancestors = generateSequence(n.parent) { it.parent }.mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }.toList()
            nodes.put(JSONObject().put("id", n.id).put("tag", n.config.getOrNull(SemanticsProperties.TestTag) ?: "")
                .put("heading", n.config.contains(SemanticsProperties.Heading)).put("ancestors", JSONArray(ancestors))
                .put("contentDescriptions", JSONArray(n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()))
                .put("clickable", n.config.contains(SemanticsActions.OnClick)).put("text", if(textVisual || n.config.contains(SemanticsProperties.Password)) masked else editable ?: texts.joinToString("\n"))
                .put("placed", n.layoutInfo.isPlaced).put("attached", n.layoutInfo.isAttached)
                .put("unclipped", unclipped).put("scrollAncestors", scrollAncestors)
                .put("textAlign", layouts.firstOrNull()?.layoutInput?.style?.textAlign?.toString() ?: "Start")
                .put("hex", argb ?: JSONObject.NULL)
                .put("alpha", if (color != null && color != androidx.compose.ui.graphics.Color.Unspecified) color.alpha.toDouble() else 1.0)
                .put("x", if(textVisual) unclipped.getDouble("x") else bounds.left / 2).put("y", if(textVisual) unclipped.getDouble("y") else bounds.top / 2)
                .put("w", if(textVisual) unclipped.getDouble("w") else bounds.width / 2).put("h", if(textVisual) unclipped.getDouble("h") else bounds.height / 2))
        }
        if(confirmation) {
            val panel=node("backup-confirm-card").fetchSemanticsNode().boundsInWindow
            val probes=(0 until nodes.length()).map { nodes.getJSONObject(it) }.filter {
                !it.isNull("hex") && it.optString("text").isNotEmpty() && "backup-confirm-card" in (0 until it.getJSONArray("ancestors").length()).map { index -> it.getJSONArray("ancestors").getString(index) }
            }
            val evidence=ConformanceCapture.validate(base,composed,listOf(JSONObject().put("x",panel.left/2).put("y",panel.top/2).put("w",panel.width/2).put("h",panel.height/2)),windows.size,base,probes)
            File(out,"window-capture.json").writeText(evidence.toString(2))
            check(evidence.getString("status")=="VALID_CAPTURE") { "Invalid real dialog capture" }
        }
        return nodes
    }

    @Test fun backupConformance() = verify("38-backup-restore-s4",false)
    @Test fun backupConfirmationConformance() = verify("38-backup-restore-confirm",true)
    private fun verify(screen: String, confirmation: Boolean) {
        val app=File(System.getProperty("finecoach.storageProjectDirectory"))
        val out=File(app,"build/outputs/conformance/$screen").apply { mkdirs() }
        val hashes=mutableListOf<String>(); var nodes=JSONArray()
        for(run in 1..2) { nodes=render(out,screen,confirmation); hashes+=MessageDigest.getInstance("SHA-256").digest(File(out,"$screen.android.png").readBytes()).joinToString("") { "%02x".format(it) }; close() }
        File(out,"$screen.nodes.json").writeText(JSONObject().put("nodes",nodes).toString(2))
        val design=ImageIO.read(File(app.parentFile.parentFile,"design/m1-b-hifi/screens/$screen.png"))
        val actualImage=ImageIO.read(File(out,"$screen.android.png"))
        check(design.width==actualImage.width && design.height==actualImage.height)
        var different=0
        for(y in 0 until design.height) for(x in 0 until design.width) {
            val a=design.getRGB(x,y); val b=actualImage.getRGB(x,y)
            if(listOf(16,8,0).sumOf { kotlin.math.abs(((a shr it) and 255)-((b shr it) and 255)) }>24) different++
        }
        File(out,"pixel-difference.json").writeText(JSONObject().put("width",design.width).put("height",design.height).put("thresholdRgbSum",24).put("differentPixels",different).put("percent",different*100.0/(design.width*design.height)).toString(2))
        val result=ConformanceComparison.run(app.parentFile,out,nodes,emptyMap(),screen,"design/m1-b-hifi/screens/$screen.png")
        result.put("stability",JSONObject().put("renderCount",2).put("sha256",JSONArray(hashes)).put("stable",hashes.distinct().size==1))
        ConformanceComparison.writeReports(out,result)
        val board=JSONObject(File(app.parentFile,"design-assets/conformance/$screen.layers.json").readText()).getJSONArray("layers")
        val observed=result.getJSONArray("elements")
        val proposal=JSONArray()
        for(i in 0 until board.length()) {
            val layer=board.getJSONObject(i)
            val row=(0 until observed.length()).map { observed.getJSONObject(it) }.singleOrNull { it.getString("path")==layer.getString("path") }
            val actual=row?.optJSONObject("actual")
            val bounds=actual?.optJSONObject("unclipped") ?: actual
            val delta=JSONObject()
            if(bounds!=null) for(key in listOf("x","y","w","h")) delta.put(key,bounds.optDouble(key)-layer.getDouble(key))
            proposal.put(JSONObject().put("path",layer.getString("path")).put("design",layer).put("implementation",bounds ?: JSONObject.NULL).put("delta",delta).put("status",row?.optString("status") ?: "MISSING")
                .put("owner",if(row?.optString("status")=="PASS") "RESOLVED_S4_D11" else "HEADER_BASELINE_GAP_REQUIRES_BOARD_REVIEW"))
        }
        File(out,"proposed-board.json").writeText(JSONObject().put("status","PROPOSAL_ONLY_NO_BASELINE_CHANGE").put("layers",proposal).toString(2))
        Assert.assertEquals("Stable capture",1,hashes.distinct().size)
        Assert.assertTrue("Backup strict: see $screen.report.json",result.getBoolean("gatePassed"))
    }
}

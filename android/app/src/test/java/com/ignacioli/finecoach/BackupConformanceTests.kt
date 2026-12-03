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
    private fun render(out: File): JSONArray {
        val state=backupFailureFixture()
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
        File(out,"38-backup-restore-s4.android.png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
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
            val argb = if (color != null && color != androidx.compose.ui.graphics.Color.Unspecified) "#%06x".format(color.toArgb() and 0xffffff) else null
            val bounds = n.boundsInRoot
            val unclipped = JSONObject().put("x", n.positionInRoot.x / 2).put("y", n.positionInRoot.y / 2).put("w", n.size.width / 2.0).put("h", n.size.height / 2.0)
            val scrollAncestors = JSONArray()
            generateSequence(n.parent) { it.parent }.filter { it.config.contains(SemanticsActions.ScrollBy) }.forEach { parent ->
                val b = parent.boundsInRoot
                scrollAncestors.put(JSONObject().put("tag", parent.config.getOrNull(SemanticsProperties.TestTag) ?: "").put("x", b.left / 2).put("y", b.top / 2).put("w", b.width / 2).put("h", b.height / 2))
            }
            val ancestors = generateSequence(n.parent) { it.parent }.mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }.toList()
            nodes.put(JSONObject().put("id", n.id).put("tag", n.config.getOrNull(SemanticsProperties.TestTag) ?: "")
                .put("heading", n.config.contains(SemanticsProperties.Heading)).put("ancestors", JSONArray(ancestors))
                .put("contentDescriptions", JSONArray(n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()))
                .put("clickable", n.config.contains(SemanticsActions.OnClick)).put("text", editable ?: texts.joinToString("\n"))
                .put("placed", n.layoutInfo.isPlaced).put("attached", n.layoutInfo.isAttached)
                .put("unclipped", unclipped).put("scrollAncestors", scrollAncestors)
                .put("textAlign", layouts.firstOrNull()?.layoutInput?.style?.textAlign?.toString() ?: "Start")
                .put("hex", argb ?: JSONObject.NULL)
                .put("alpha", if (color != null && color != androidx.compose.ui.graphics.Color.Unspecified) color.alpha.toDouble() else 1.0)
                .put("x", bounds.left / 2).put("y", bounds.top / 2).put("w", bounds.width / 2).put("h", bounds.height / 2))
        }
        return nodes
    }

    @Test fun backupConformance() {
        val app=File(System.getProperty("finecoach.storageProjectDirectory"))
        val out=File(app,"build/outputs/conformance/38-backup-restore-s4").apply { mkdirs() }
        val hashes=mutableListOf<String>(); var nodes=JSONArray()
        for(run in 1..2) { nodes=render(out); hashes+=MessageDigest.getInstance("SHA-256").digest(File(out,"38-backup-restore-s4.android.png").readBytes()).joinToString("") { "%02x".format(it) }; close() }
        File(out,"38-backup-restore-s4.nodes.json").writeText(JSONObject().put("nodes",nodes).toString(2))
        val result=ConformanceComparison.run(app.parentFile,out,nodes,emptyMap(),"38-backup-restore-s4","design/m1-b-hifi/screens/38-backup-restore-s4.png")
        result.put("stability",JSONObject().put("renderCount",2).put("sha256",JSONArray(hashes)).put("stable",hashes.distinct().size==1))
        ConformanceComparison.writeReports(out,result)
        val board=JSONObject(File(app.parentFile,"design-assets/conformance/38-backup-restore-s4.layers.json").readText()).getJSONArray("layers")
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
        Assert.assertTrue("Backup strict: see 38-backup-restore-s4.report.json",result.getBoolean("gatePassed"))
    }
}

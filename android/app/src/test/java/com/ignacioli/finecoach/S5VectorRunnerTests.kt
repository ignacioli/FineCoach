// fictional-data: deterministic S5 copy and timing scenarios only.
package com.ignacioli.finecoach

import com.ignacioli.finecoach.core.systementry.SessionActivityProjection
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import org.junit.Test

class S5VectorRunnerTests {
    @Test @Suppress("UNCHECKED_CAST") fun activity() {
        val manifestFile = File(VectorFiles.root, "s5-manifest.json")
        val manifest = VectorJSON(manifestFile.readText()).parse() as Map<String, Any?>
        val entries = manifest.getValue("vectors") as List<Map<String, Any?>>
        check(manifest["version"] == 1L && manifest["count"] == 8L && entries.size == 8 && entries.map { it["id"] }.toSet().size == 8)
        for (entry in entries) {
            val file = File(VectorFiles.root, entry["path"] as String)
            check(file.canonicalPath.startsWith(File(VectorFiles.root, "s5").canonicalPath + File.separator))
            check(digest(file) == entry["sha256"])
            val root = VectorJSON(file.readText()).parse() as Map<String, Any?>
            check(root["id"] == entry["id"])
            val given = root.getValue("given") as Map<String, Any?>
            val now = Instant.parse((given.getValue("clock") as Map<*, *>)["now"] as String)
            check(entry["androidAdapter"] == "s5.activity" && entry["iosAdapter"] == "s5.activity")
            SharedVectorRunner(false, setOf("s5.activity")) { op, args ->
                check(op == "s5.activity")
                val p = SessionActivityProjection(args["exerciseName"] as String, (args["completedSetCount"] as Long).toInt(), (args["restEndsAt"] as String?)?.let(Instant::parse))
                mapOf("title" to p.title, "secondary" to p.secondaryText(now), "overdue" to p.isOverdue(now),
                    "compact" to p.compactTrailingText(now), "chip" to p.shortCriticalText(now), "restBody" to SessionActivityProjection.restEndBody(p.exerciseName))
            }.run(file.readBytes(), file.name)
            VectorFiles.report(file)
        }
        println("S5-MANIFEST sha256=${digest(manifestFile)} count=8 executed=8")
    }
    private fun digest(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
}

// fictional-data: deterministic S5 copy and timing scenarios only.
package com.ignacioli.finecoach

import com.ignacioli.finecoach.core.systementry.SessionActivityProjection
import com.ignacioli.finecoach.core.systementry.WidgetTodayProjection
import com.ignacioli.finecoach.core.domain.appointment.*
import com.ignacioli.finecoach.core.domain.common.StudentID
import java.time.*
import java.util.Locale
import java.util.UUID
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import org.junit.After
import org.junit.Before
import org.junit.Test

class S5VectorRunnerTests {
    private var previousLocale: Locale? = null

    @Before fun lockChineseLocale() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.SIMPLIFIED_CHINESE)
    }

    @After fun restoreLocale() {
        previousLocale?.let(Locale::setDefault)
    }
    @Test @Suppress("UNCHECKED_CAST") fun activity() {
        val manifestFile = File(VectorFiles.root, "s5-manifest.json")
        val manifest = VectorJSON(manifestFile.readText()).parse() as Map<String, Any?>
        val entries = manifest.getValue("vectors") as List<Map<String, Any?>>
        check(manifest["version"] == 1L && manifest["count"] == 17L && entries.size == 17 && entries.map { it["id"] }.toSet().size == 17)
        for (entry in entries) {
            val file = File(VectorFiles.root, entry["path"] as String)
            check(file.canonicalPath.startsWith(File(VectorFiles.root, "s5").canonicalPath + File.separator))
            check(digest(file) == entry["sha256"])
            val root = VectorJSON(file.readText()).parse() as Map<String, Any?>
            check(root["id"] == entry["id"])
            val given = root.getValue("given") as Map<String, Any?>
            val now = Instant.parse((given.getValue("clock") as Map<*, *>)["now"] as String)
            check(entry["androidAdapter"] == entry["iosAdapter"] && entry["androidAdapter"] in setOf("s5.activity", "s5.widget"))
            SharedVectorRunner(false, setOf("s5.activity", "s5.widget")) { op, args ->
                if (op == "s5.widget") return@SharedVectorRunner widget(args, now, ZoneId.of(given["timeZone"] as String))
                check(op == "s5.activity")
                val p = SessionActivityProjection(args["exerciseName"] as String, (args["completedSetCount"] as Long).toInt(), (args["restEndsAt"] as String?)?.let(Instant::parse))
                mapOf("title" to p.title, "secondary" to p.secondaryText(now), "overdue" to p.isOverdue(now),
                    "compact" to p.compactTrailingText(now), "chip" to p.shortCriticalText(now), "restBody" to SessionActivityProjection.restEndBody(p.exerciseName))
            }.run(file.readBytes(), file.name)
            VectorFiles.report(file)
        }
        println("S5-MANIFEST sha256=${digest(manifestFile)} count=17 executed=17")
    }
    @Suppress("UNCHECKED_CAST") private fun widget(args: Map<String, Any?>, now: Instant, zone: ZoneId): Map<String, Any?> {
        val rows = args["appointments"] as List<Map<String, Any?>>
        val names = rows.associate { StudentID.parse(it["id"] as String) to it["name"] as String }
        val appointments = rows.map { row -> Appointment(UUID.fromString(row["id"] as String), StudentID.parse(row["id"] as String),
            date = LocalDate.parse(row["date"] as String), startTime = LocalTime.parse(row["time"] as String),
            status = AppointmentStatus.valueOf(row["status"] as String), createdAtUTC = now, updatedAtUTC = now) }
        val p = WidgetTodayProjection.build(appointments, { names.getValue(it) }, now, zone)
        return mapOf("state" to p.displayState(now, zone).name, "remaining" to p.remainingCount(now, zone).toLong(),
            "next" to p.nextEntry(now, zone)?.appointmentID, "medium" to p.mediumEntries(now, zone).map { it.appointmentID },
            "finished" to p.finishedCount.toLong(), "timeline" to WidgetTodayProjection.timelineDates(p, now, zone).map { it.toString() })
    }
    private fun digest(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
}

// fictional-data: only synthetic PNG bytes and source/type contracts; no personal records.
package com.ignacioli.finecoach.reporting

import com.ignacioli.finecoach.core.reporting.*
import java.io.File
import java.lang.reflect.Modifier
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class ShareReportPrivacyTests {
    @get:Rule val temp = TemporaryFolder()
    @Test fun dtoHasAnExactAllowlistIncludingEveryNestedPayload() {
        val fields = mapOf(
            ShareReportDTO::class.java to setOf("schemaVersion", "studentDisplayName", "sessionDateUTC", "durationSeconds", "trainingFocus", "studentFacingSummary", "trainingVolume", "exercises", "personalBests", "gainRows", "milestoneSessionNumber", "attendanceStreakWeeks"),
            ShareReportSetDTO::class.java to setOf("orderIndex", "summary", "repetitionCount"),
            ShareReportExerciseDTO::class.java to setOf("displayName", "confirmedSets", "equipmentIcon", "primaryBodyPart", "secondaryBodyParts"),
            ShareReportBestDTO::class.java to setOf("displayName", "kind", "summary"),
            ShareReportGainDTO::class.java to setOf("displayName", "isNewRecord", "previous", "current"))
        fields.forEach { (type, expected) -> assertEquals(type.name, expected, type.declaredFields.filterNot { Modifier.isStatic(it.modifiers) || it.isSynthetic }.map { it.name }.toSet()) }
    }
    @Test fun generationSourcesCannotReferenceSensitiveStorageOrFields() {
        val app = File(System.getProperty("finecoach.storageProjectDirectory"))
        val base = File(app, "src/main/java/com/ignacioli/finecoach")
        val forbidden = Regex("\\b(?:BodyMeasurement\\w*|BodyMetric\\w*|bodyMass\\w*|bodyFat\\w*|waist\\w*|injury\\w*|phone\\w*|wechat\\w*|privateCoachNote|actionPrivateNote|StudentEntity|StudentRecord)\\b", RegexOption.IGNORE_CASE)
        val files = listOf("core/reporting", "features/share").flatMap { File(base,it).walkTopDown().filter { f -> f.extension == "kt" }.toList() }
        assertTrue(files.isNotEmpty())
        files.forEach { assertFalse(it.name, forbidden.containsMatchIn(it.readText())) }
    }
    @Test fun defaultsKeepPersonalBestsAndVolumeAndGainsOff() {
        val selection = ShareReportSelection()
        assertTrue(selection.trainingRecord && selection.exercisesAndSets && selection.summary)
        assertFalse(selection.personalBests || selection.trainingVolume || selection.gains)
    }
    @Test fun normalCloseRemovesOnlyOwnedPngs() {
        val untouched = File(temp.root,"unrelated").apply { writeText("fixture") }
        val lease = TempReportLease(temp.root)
        val files = lease.write(listOf(png()))
        assertEquals("report-1.png", files.single().name)
        assertArrayEquals(png(), files.single().readBytes())
        lease.close(); lease.close()
        assertFalse(files.single().exists()); assertTrue(untouched.exists())
    }
    @Test fun startupCleanupRemovesAbandonedFlowsWithoutARestorePointer() {
        val files = TempReportLease(temp.root).write(listOf(png(),png()))
        TempReportLease.cleanupOrphans(temp.root)
        assertTrue(files.none { it.exists() })
        val app=File(System.getProperty("finecoach.storageProjectDirectory"))
        val source=File(app,"src/main/java/com/ignacioli/finecoach/storage/backup/FileFlowJanitor.kt").readText()
        assertTrue(source.indexOf("TempReportLease.cleanupOrphans") < source.indexOf("if (!GenerationFiles.pointer"))
    }
    @Test fun providerPathAndReadGrantAreNarrow() {
        val app=File(System.getProperty("finecoach.storageProjectDirectory"))
        val factory=javax.xml.parsers.DocumentBuilderFactory.newInstance()
        val paths=factory.newDocumentBuilder().parse(File(app,"src/main/res/xml/share_report_paths.xml"))
        val entries=paths.documentElement.childNodes
        val elements=(0 until entries.length).mapNotNull { entries.item(it) as? org.w3c.dom.Element }
        assertEquals(2,elements.size); assertTrue(elements.all { it.tagName=="cache-path" })
        assertEquals(setOf("share-report-flows/","archive-export-flows/"),elements.map { it.getAttribute("path") }.toSet())
        assertEquals(setOf("reports","archives"),elements.map { it.getAttribute("name") }.toSet())
        val source=File(app,"src/main/java/com/ignacioli/finecoach/platform/files/ShareReportFiles.kt").readText()
        assertTrue(source.contains("Intent.FLAG_GRANT_READ_URI_PERMISSION"))
        assertFalse(source.contains("FLAG_GRANT_WRITE_URI_PERMISSION"))
        assertFalse(source.contains("FLAG_GRANT_PERSISTABLE_URI_PERMISSION"))
    }
    private fun png() = listOf(137,80,78,71,13,10,26,10,0).map { it.toByte() }.toByteArray()
}

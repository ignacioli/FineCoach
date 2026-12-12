// fictional-data: only public checked-in golden fixtures and synthetic local rows.
package com.ignacioli.finecoach.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.interop.fcbk.*
import com.ignacioli.finecoach.interop.GoldenSupport
import com.ignacioli.finecoach.storage.*
import com.ignacioli.finecoach.storage.backup.*
import com.ignacioli.finecoach.storage.repository.StudentRepository
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.StudentID
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

internal fun backupTest(action: (Context) -> Unit) {
    val worker = Executors.newSingleThreadExecutor()
    try { worker.submit(Callable { action(ApplicationProvider.getApplicationContext()) }).get() }
    finally { worker.shutdownNow() }
}
internal fun goldenFrames() = GoldenSupport.expected(GoldenSupport.entries("fcbk").first { it.containsKey("expectedPath") })
internal fun password() = (GoldenSupport.params("fcbk")["passwordNFC"] as JsonString).value
internal fun sameFrames(expected: List<InteropFrame>, actual: List<InteropFrame>) {
    assertEquals(expected.map { it.section }.toSet(), actual.map { it.section }.toSet())
    for (section in 1..16) {
        val e = expected.filter { it.section == section }.map { it.value(CanonicalJsonProfile.FCBK) }
        val a = actual.filter { it.section == section }.map { it.value(CanonicalJsonProfile.FCBK) }
        assertEquals(e.size, a.size)
        assertTrue(e.toSet() == a.toSet()) // Record identity/order is not a section contract.
    }
}
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupInventoryMapperTests {
    private fun withDb(action: (FineCoachDatabase) -> Unit) = backupTest { context ->
        context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        val db = FineCoachDatabaseFactory.create(context)
        try { action(db) } finally { db.close(); context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME) }
    }
    @Test fun allIosSectionsMapToLiveTablesAndExportEveryField() = withDb { db ->
        val expected = goldenFrames()
        BackupInventoryMapper.write(db, BackupInventoryMapper.prepare(expected))
        val actual = BackupInventoryMapper.collect(db)
        sameFrames(expected, actual)
        assertEquals(1, db.t006aStudentDao().list(true).size)
        for (section in 1..16) {
            val e = expected.filter { it.section == section }.map { it.value(CanonicalJsonProfile.FCBK).keys }
            val a = actual.filter { it.section == section }.map { it.value(CanonicalJsonProfile.FCBK).keys }
            assertEquals(e, a)
        }
    }
    @Test fun exportOmitsBuiltInMetricsAndRestoreReseedsThemForReferencingMeasurements() = withDb { db ->
        val profile = CanonicalJsonProfile.FCBK
        val base = goldenFrames()
        val studentID = (base.first { it.section == 16 }.value(profile)["studentID"] as JsonString).value
        val builtInID = "00000000-0000-0000-0000-00000000B002"
        val measurement = JsonObject.build {
            put("createdAtUTC", "2026-10-09T08:00:00Z"); put("enteredUnit", "kg"); put("id", "ABCDEFAB-CDEF-ABCD-EFAB-000000000020")
            put("localCalendarDay", JsonObject.build { put("day", 9); put("month", 10); put("year", 2026) })
            put("metricID", builtInID); put("studentID", studentID); put("updatedAtUTC", "2026-10-09T08:00:00Z"); put("value", "70.5")
        }
        val manifest = base.first().value(profile)
        val updated = JsonObject.fromMap(manifest.entries + mapOf("bodyMeasurementCount" to JsonNumber.of(2), "recordCount" to JsonNumber.of(base.size + 1)))
        val frames = listOf(InteropFrame(1, CanonicalJsonEncoder.encodeToUtf8Bytes(updated, profile))) + base.drop(1) + InteropFrame(16, CanonicalJsonEncoder.encodeToUtf8Bytes(measurement, profile))
        BackupInventoryMapper.write(db, BackupInventoryMapper.prepare(frames))
        // Restore re-seeded all eight built-in rows and the referencing measurement is intact.
        db.openHelper.readableDatabase.query("SELECT count(*) FROM body_metric_definitions WHERE kind = 'builtIn' AND studentID IS NULL").use { it.moveToFirst(); assertEquals(8, it.getInt(0)) }
        db.openHelper.readableDatabase.query("SELECT value, enteredUnit FROM body_measurements WHERE metricID = ?", arrayOf(builtInID.lowercase())).use { assertTrue(it.moveToFirst()); assertEquals("70.5", it.getString(0)); assertEquals("kg", it.getString(1)) }
        // Export writes only custom metrics; counts match the real frames, and the file validates again.
        val exported = BackupInventoryMapper.collect(db)
        val metrics = exported.filter { it.section == 15 }.map { it.value(profile) }
        assertEquals(1, metrics.size)
        assertTrue(metrics.all { (it["kind"] as JsonString).value == "custom" && it.containsKey("studentID") })
        val exportedManifest = exported.first().value(profile)
        assertEquals(metrics.size, exportedManifest.requireInt("bodyMetricCount"))
        assertEquals(2, exportedManifest.requireInt("bodyMeasurementCount"))
        assertEquals(exported.size, exportedManifest.requireInt("recordCount"))
        assertEquals(2, exported.count { it.section == 16 })
        sameFrames(frames, exported)
        BackupInventoryMapper.prepare(exported)
    }
    @Test fun sharedBuiltInReferenceVectorRestoresAndReExportsCustomMetricsOnly() = withDb { db ->
        val file = java.io.File(GoldenSupport.root, "fcbk/android/fcbk-android-builtin-metric-ref-nfc.fcbk").readBytes()
        val frames = FcbkCodec.decode(file, password())
        assertEquals(listOf("custom"), frames.filter { it.section == 15 }.map { (it.value(CanonicalJsonProfile.FCBK)["kind"] as JsonString).value })
        BackupInventoryMapper.write(db, BackupInventoryMapper.prepare(frames))
        db.openHelper.readableDatabase.query("SELECT count(*) FROM body_metric_definitions WHERE kind = 'builtIn'").use { it.moveToFirst(); assertEquals(8, it.getInt(0)) }
        sameFrames(frames, BackupInventoryMapper.collect(db))
    }
    @Test fun legacyBackupsCarryingBuiltInMetricRowsStillRestoreWithoutDuplicates() = withDb { db ->
        val profile = CanonicalJsonProfile.FCBK
        val base = goldenFrames()
        val builtIn = JsonObject.build {
            put("createdAtUTC", "2026-10-09T08:00:00Z"); put("currentUnit", "kg"); put("id", "00000000-0000-0000-0000-00000000B002")
            put("kind", "builtIn"); put("lifecycle", "active"); put("name", "Weight"); put("unitRuleKind", "weight"); put("updatedAtUTC", "2026-10-09T08:00:00Z")
        }
        val manifest = base.first().value(profile)
        val updated = JsonObject.fromMap(manifest.entries + mapOf("bodyMetricCount" to JsonNumber.of(2), "recordCount" to JsonNumber.of(base.size + 1)))
        val frames = listOf(InteropFrame(1, CanonicalJsonEncoder.encodeToUtf8Bytes(updated, profile))) + base.drop(1) + InteropFrame(15, CanonicalJsonEncoder.encodeToUtf8Bytes(builtIn, profile))
        BackupInventoryMapper.write(db, BackupInventoryMapper.prepare(frames))
        db.openHelper.readableDatabase.query("SELECT count(*) FROM body_metric_definitions WHERE kind = 'builtIn'").use { it.moveToFirst(); assertEquals(8, it.getInt(0)) }
    }
    @Test fun restoredTemplatesGetPositiveRevisionSoTheTemplateListLoads() = withDb { db ->
        BackupInventoryMapper.write(db, BackupInventoryMapper.prepare(goldenFrames()))
        val revisions = db.openHelper.readableDatabase.query("SELECT revision FROM training_templates").use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }.toList()
        }
        assertTrue("golden backup must contain a template", revisions.isNotEmpty())
        // Revision(0) is rejected by the domain type, which made the template list fail after a restore.
        revisions.forEach { assertTrue("revision $it must be positive", it.toULong() > 0uL) }
    }
    @Test fun androidExportEncryptsAndT012ReadsEveryFieldBack() = withDb { db ->
        BackupInventoryMapper.write(db, BackupInventoryMapper.prepare(goldenFrames()))
        val source = BackupInventoryMapper.collect(db)
        val fixed = InteropRandom { count -> ByteArray(count) { it.toByte() } }
        val encoded = FcbkCodec.encode(source, password(), fixed)
        sameFrames(source, FcbkCodec.decode(encoded, password()))
        assertArrayEquals(encoded, FcbkCodec.encode(source, password(), fixed))
    }
    @Test fun missingRequiredForeignKeyFailsBeforeWriting() = withDb { db ->
        val frames = goldenFrames()
        val changed = frames.map { if(it.section == 2) InteropFrame(2, it.jsonUTF8.toString(Charsets.UTF_8).replace("000000000001", "000000000099").toByteArray()) else it }
        assertThrows(FcbkException::class.java) { BackupInventoryMapper.prepare(changed) }
        db.openHelper.readableDatabase.query("SELECT count(*) FROM students").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
    }
    @Test fun optionalReportTimestampAndModuleOverrideAreNotDropped() = withDb { db ->
        val frames = goldenFrames().map { frame ->
            if(frame.section != 7) frame else {
                val value = frame.value(CanonicalJsonProfile.FCBK)
                val report = JsonObject.fromMap(value.requireObject("report").entries + ("handedToSystemAtUTC" to JsonString("2026-10-09T08:00:00Z")))
                val modules = JsonObject.fromMap(value.requireObject("modules").entries + ("studentDisplayNameOverride" to JsonString("fictional-data override")))
                InteropFrame(7, CanonicalJsonEncoder.encodeToUtf8Bytes(JsonObject.of("report" to report, "modules" to modules), CanonicalJsonProfile.FCBK))
            }
        }
        BackupInventoryMapper.write(db, BackupInventoryMapper.prepare(frames))
        sameFrames(frames, BackupInventoryMapper.collect(db))
    }
    @Test fun duplicateActivePackagesAreRejectedBeforeCandidateCreation() = withDb { _ ->
        val original = goldenFrames()
        val extra = original.first { it.section == 11 }.let { frame ->
            val value = frame.value(CanonicalJsonProfile.FCBK)
            InteropFrame(11, CanonicalJsonEncoder.encodeToUtf8Bytes(JsonObject.fromMap(value.entries + ("id" to JsonString(UUID(0, 99).toString()))), CanonicalJsonProfile.FCBK))
        }
        val manifest = original.first().value(CanonicalJsonProfile.FCBK)
        val updated = JsonObject.fromMap(manifest.entries + mapOf("coursePackageCount" to JsonNumber.of(2), "recordCount" to JsonNumber.of(original.size + 1)))
        val frames = listOf(InteropFrame(1, CanonicalJsonEncoder.encodeToUtf8Bytes(updated, CanonicalJsonProfile.FCBK))) + original.drop(1) + extra
        assertThrows(FcbkException::class.java) { BackupInventoryMapper.prepare(frames) }
    }
    @Test fun existingIosCompatibleBillingResidueSurvivesBackupAndRestore() = withDb { db ->
        val original = goldenFrames()
        val appointment = original.first { it.section == 9 }.value(CanonicalJsonProfile.FCBK)["id"]!!
        val frames = original.map { frame -> if(frame.section != 12) frame else {
            val value = frame.value(CanonicalJsonProfile.FCBK)
            InteropFrame(12, CanonicalJsonEncoder.encodeToUtf8Bytes(JsonObject.fromMap(value.entries + ("linkedAppointmentID" to appointment)), CanonicalJsonProfile.FCBK))
        } }
        BackupInventoryMapper.write(db, BackupInventoryMapper.prepare(frames))
        val student = frames.first { it.section == 2 }.value(CanonicalJsonProfile.FCBK)
        val result = runBlocking { StudentRepository(db, AppClock { Instant.parse("2026-10-09T08:00:00Z") }).delete(StudentID.fromUUID(UUID.fromString(student.optionalString("id"))), student.optionalString("displayName")!!) }
        assertTrue(result is ApplicationResult.Success)
        val exported = BackupInventoryMapper.collect(db)
        assertTrue(exported.none { it.section == 2 || it.section == 6 || it.section == 9 })
        assertEquals(1, exported.count { it.section == 11 }); assertEquals(1, exported.count { it.section == 12 })
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = GenerationFiles.newName()
        val restored = FineCoachDatabaseFactory.openNamed(context, name)
        try {
            BackupInventoryMapper.write(restored, BackupInventoryMapper.prepare(exported))
            sameFrames(exported, BackupInventoryMapper.collect(restored))
        } finally { restored.close(); context.deleteDatabase(name) }
    }
}

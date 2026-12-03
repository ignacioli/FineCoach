// fictional-data: public golden and isolated synthetic databases only.
package com.ignacioli.finecoach.backup

import android.content.Context
import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.interop.fcbk.*
import com.ignacioli.finecoach.storage.*
import com.ignacioli.finecoach.storage.backup.*
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RestorePipelineTests {
    private fun run(action: (Context, FineCoachDatabase) -> Unit) = backupTest { context ->
        fun clean() {
            context.databaseList().filter { it == FineCoachDatabaseFactory.DATABASE_NAME || it.startsWith("restore-") }.forEach { context.deleteDatabase(it) }
            File(context.filesDir, "backup-generations").deleteRecursively()
            File(context.cacheDir, "backup-flow").deleteRecursively()
        }
        clean()
        val db = FineCoachDatabaseFactory.create(context)
        try {
            BackupInventoryMapper.write(db, BackupInventoryMapper.prepare(goldenFrames()))
            db.openHelper.writableDatabase.execSQL("UPDATE students SET displayName = 'fictional-data-old'")
            GenerationFiles.atomicWrite(GenerationFiles.pointer(context), FineCoachDatabaseFactory.DATABASE_NAME)
            action(context, db)
        } finally { db.close(); clean() }
    }
    private fun bytes() = FcbkCodec.encode(goldenFrames(), password(), InteropRandom { n -> ByteArray(n) { it.toByte() } })
    private fun snapshot(db: FineCoachDatabase): Map<String, Pair<Int, String>> {
        val sql = db.openHelper.readableDatabase
        val tables = sql.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name").use { c -> buildList { while(c.moveToNext()) add(c.getString(0)) } }
        return tables.associateWith { name ->
            val rows = sql.query("SELECT * FROM `$name`").use { c -> buildList {
                while(c.moveToNext()) add((0 until c.columnCount).joinToString("") { i -> if(c.isNull(i)) "-1:" else c.getString(i).let { "${it.toByteArray().size}:$it" } })
            } }.sorted()
            val digest = MessageDigest.getInstance("SHA-256")
            for (row in rows) { val b = row.toByteArray(); digest.update(ByteBuffer.allocate(4).putInt(b.size).array()); digest.update(b) }
            rows.size to digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
    private fun rejects(expected: FcbkError, mutation: (ByteArray) -> ByteArray = { it }, wrong: Boolean = false) = run { c, old ->
        val before = snapshot(old)
        val file = mutation(bytes())
        val error = assertThrows(FcbkException::class.java) {
            CandidateDatabaseBuilder(c).build(file, if(wrong) "fictional-data-wrong" else password(), old, Long.MAX_VALUE)
        }
        assertEquals(expected, error.code)
        assertTrue(before == snapshot(old))
        assertEquals(FineCoachDatabaseFactory.DATABASE_NAME, GenerationFiles.currentName(c))
        assertTrue(c.databaseList().none { it.startsWith("restore-") })
        val reopened = FineCoachDatabaseFactory.create(c)
        try { assertTrue(before == snapshot(reopened)) } finally { reopened.close() }
    }
    @Test fun wrongPasswordLeavesAllTableCountsAndContentHashesUnchanged() = rejects(FcbkError.AUTHENTICATION_FAILED, wrong = true)
    @Test fun tamperingLeavesAllTableCountsAndContentHashesUnchanged() = rejects(FcbkError.AUTHENTICATION_FAILED, { it.also { b -> b[b.lastIndex] = (b.last().toInt() xor 1).toByte() } })
    @Test fun preV3PayloadLeavesAllTableCountsAndContentHashesUnchanged() = rejects(FcbkError.INCOMPATIBLE_PAYLOAD_VERSION, { it.also { b -> ByteBuffer.wrap(b).putShort(8, 2) } })
    @Test fun validatedCandidateSwitchesAndFactoryReopensSelectedGeneration() = run { c, old ->
        val before = snapshot(old)
        val candidate = CandidateDatabaseBuilder(c).build(bytes(), password(), old, Long.MAX_VALUE)
        assertTrue(before == snapshot(old))
        val live = RestoreGenerationSwitcher(c).switch(old, candidate)
        try { sameFrames(goldenFrames(), BackupInventoryMapper.collect(live)) } finally { live.close() }
        assertTrue(c.getDatabasePath(FineCoachDatabaseFactory.DATABASE_NAME).isFile)
        val reopened = FineCoachDatabaseFactory.create(c)
        try { sameFrames(goldenFrames(), BackupInventoryMapper.collect(reopened)) } finally { reopened.close() }
    }
    @Test fun killedAfterCandidateWriteCleansOrphanAndKeepsOldStore() = run { c, old ->
        val before = snapshot(old)
        val candidate = CandidateDatabaseBuilder(c).build(bytes(), password(), old, Long.MAX_VALUE)
        old.close()
        FileFlowJanitor.cleanup(c)
        assertFalse(c.getDatabasePath(candidate.name).exists())
        val live = FineCoachDatabaseFactory.create(c)
        try { assertTrue(before == snapshot(live)) } finally { live.close() }
    }
    @Test fun killedAfterPointerTempWriteBeforeRenameDiscardsOnlyCandidateAndTemp() = run { c, old ->
        val before = snapshot(old)
        val candidate = CandidateDatabaseBuilder(c).build(bytes(), password(), old, Long.MAX_VALUE)
        GenerationFiles.atomicWrite(GenerationFiles.intent(c), candidate.previousName + "\n" + candidate.name)
        File(GenerationFiles.directory(c), "current.tmp").writeText(candidate.name)
        val flow = File(c.cacheDir, "backup-flow").also { it.mkdirs() }
        File(flow, "payload.tmp").writeText("fictional-data")
        val unrelated = File(c.cacheDir, "fictional-unrelated").also { it.writeText("fictional-data") }
        old.close()
        FileFlowJanitor.cleanup(c)
        assertFalse(c.getDatabasePath(candidate.name).exists())
        assertFalse(File(GenerationFiles.directory(c), "current.tmp").exists())
        assertFalse(flow.exists()); assertTrue(unrelated.isFile); unrelated.delete()
        val live = FineCoachDatabaseFactory.create(c)
        try { assertTrue(before == snapshot(live)) } finally { live.close() }
    }
    @Test fun killedAfterRenameVerifiesNewStoreBeforeCleaningOldGeneration() = run { c, old ->
        val candidate = CandidateDatabaseBuilder(c).build(bytes(), password(), old, Long.MAX_VALUE)
        GenerationFiles.atomicWrite(GenerationFiles.intent(c), candidate.previousName + "\n" + candidate.name)
        GenerationFiles.atomicWrite(GenerationFiles.pointer(c), candidate.name)
        old.close()
        FileFlowJanitor.cleanup(c)
        assertTrue(c.getDatabasePath(candidate.name).isFile)
        val live = FineCoachDatabaseFactory.create(c)
        try { sameFrames(goldenFrames(), BackupInventoryMapper.collect(live)) } finally { live.close() }
    }
    @Test fun candidateCarriesOnlyMissingIdentityForSurvivingStudents() = run { c, old ->
        val source = "00000000-0000-0000-0000-000000000091"
        val sid = goldenFrames().first { it.section == 2 }.value(CanonicalJsonProfile.FCBK).optionalString("id")!!
        val sql = old.openHelper.writableDatabase
        sql.execSQL("INSERT INTO backup_settings VALUES ('archive.sourceID', ?, 1)", arrayOf(source))
        sql.execSQL("INSERT INTO backup_settings VALUES (?, ?, 1)", arrayOf("archive.studentID.$sid", source))
        sql.execSQL("INSERT INTO backup_settings VALUES ('archive.studentID.00000000-0000-0000-0000-000000000099', ?, 1)", arrayOf(source))
        val candidate = CandidateDatabaseBuilder(c).build(bytes(), password(), old, Long.MAX_VALUE)
        val live = RestoreGenerationSwitcher(c).switch(old, candidate)
        try {
            val settings = BackupInventoryMapper.collect(live).filter { it.section == 8 }.map { it.value(CanonicalJsonProfile.FCBK) }
            assertEquals(3, settings.size)
            assertTrue(settings.any { it.optionalString("key") == "archive.sourceID" && it.optionalString("typedValue") == source })
            assertFalse(settings.any { it.optionalString("key")!!.endsWith("000000000099") })
        } finally { live.close() }
    }
    @Test fun missingSelectedCandidateRollsPointerBackWithoutCreatingEmptyDatabase() = run { c, old ->
        val before = snapshot(old)
        val candidate = CandidateDatabaseBuilder(c).build(bytes(), password(), old, Long.MAX_VALUE)
        GenerationFiles.atomicWrite(GenerationFiles.intent(c), candidate.previousName + "\n" + candidate.name)
        GenerationFiles.atomicWrite(GenerationFiles.pointer(c), candidate.name)
        old.close()
        assertTrue(c.deleteDatabase(candidate.name))
        val live = FineCoachDatabaseFactory.create(c)
        try { assertTrue(before == snapshot(live)) } finally { live.close() }
        assertEquals(candidate.previousName, GenerationFiles.currentName(c))
        assertFalse(c.getDatabasePath(candidate.name).exists())
    }
    @Test fun truncatedLengthAndSpaceArePureFailClosedJudgments() {
        val reserve = 256L * 1024 * 1024
        assertTrue(hasRestoreSpace(1, reserve + 3))
        assertFalse(hasRestoreSpace(1, reserve + 2))
        assertFalse(hasRestoreSpace(-1, Long.MAX_VALUE))
        assertFalse(hasRestoreSpace(Long.MAX_VALUE, Long.MAX_VALUE))
        assertFalse(hasRestoreSpace(0, -1))
        assertTrue(hasCompleteContainerLength(108, 10, 1))
        assertFalse(hasCompleteContainerLength(107, 10, 1))
        assertFalse(hasCompleteContainerLength(108, 10, 2))
        assertFalse(hasCompleteContainerLength(Long.MAX_VALUE, Long.MAX_VALUE, 1))
    }
    @Test fun janitorRemovesOrphanSidecarsWithAndWithoutMainFile() = run { c, old ->
        val before = snapshot(old)
        val names = listOf(GenerationFiles.newName(), GenerationFiles.newName())
        for ((index, name) in names.withIndex()) {
            if(index == 0) c.getDatabasePath(name).writeText("fictional-data")
            listOf("-wal", "-shm", "-journal").forEach { File(c.getDatabasePath(name).path + it).writeText("fictional-data") }
        }
        FileFlowJanitor.cleanup(c)
        for(name in names) for(suffix in listOf("", "-wal", "-shm", "-journal")) assertFalse(File(c.getDatabasePath(name).path + suffix).exists())
        assertTrue(c.getDatabasePath(FineCoachDatabaseFactory.DATABASE_NAME).isFile)
        assertTrue(before == snapshot(old))
    }
    @Test fun janitorWithoutPointerKeepsAllFiles() = run { c, _ ->
        GenerationFiles.remove(GenerationFiles.pointer(c))
        val name = GenerationFiles.newName()
        val files = listOf("", "-wal", "-shm", "-journal").map { File(c.getDatabasePath(name).path + it).also { f -> f.writeText("fictional-data") } }
        FileFlowJanitor.cleanup(c)
        assertTrue(files.all { it.readText() == "fictional-data" })
    }
    @Test fun janitorWithCorruptPointerKeepsAllFiles() = run { c, _ ->
        GenerationFiles.pointer(c).writeText("../fictional-data")
        val name = GenerationFiles.newName()
        val file = File(c.getDatabasePath(name).path + "-wal").also { it.writeText("fictional-data") }
        assertThrows(IllegalStateException::class.java) { FileFlowJanitor.cleanup(c) }
        assertTrue(file.readText() == "fictional-data")
    }
    @Test fun janitorKeepsSelectedGenerationAndRetainedOldSidecars() = run { c, original ->
        val first=CandidateDatabaseBuilder(c).build(bytes(),password(),original,Long.MAX_VALUE)
        val old=RestoreGenerationSwitcher(c).switch(original,first)
        try {
            val next=CandidateDatabaseBuilder(c).build(bytes(),password(),old,Long.MAX_VALUE)
            val keptFiles=listOf("-wal","-shm","-journal").map { File(c.getDatabasePath(first.name).path+it) }
            old.close()
            keptFiles.forEach { it.writeText("fictional-data-retained") }
            GenerationFiles.atomicWrite(GenerationFiles.intent(c),first.name+"\n"+next.name)
            GenerationFiles.atomicWrite(GenerationFiles.pointer(c),next.name)
            FileFlowJanitor.cleanup(c)
            assertTrue(keptFiles.all { it.readText()=="fictional-data-retained" })
            assertTrue(c.getDatabasePath(first.name).isFile)
            assertTrue(c.getDatabasePath(next.name).isFile)
            val live=FineCoachDatabaseFactory.create(c)
            try { sameFrames(goldenFrames(),BackupInventoryMapper.collect(live)) } finally { live.close() }
        } finally { old.close() }
    }
}

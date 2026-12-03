package com.ignacioli.finecoach.storage.backup

import android.content.Context
import com.ignacioli.finecoach.core.interop.fcbk.*
import com.ignacioli.finecoach.storage.FineCoachDatabase
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.Callable

/** Overflow-safe preflight. Negative or unrepresentable budgets always fail closed. */
fun hasRestoreSpace(plaintextLength: Long, availableBytes: Long): Boolean {
    val reserve = 256L * 1024 * 1024
    return plaintextLength >= 0 && availableBytes >= reserve && plaintextLength <= (availableBytes - reserve) / 3
}
fun hasCompleteContainerLength(actualBytes: Long, plaintextLength: Long, chunks: Long): Boolean =
    plaintextLength in 1..536870912 && chunks in 1..512 &&
        chunks == (plaintextLength + 1048575) / 1048576 && actualBytes == 82 + plaintextLength + chunks * 16

class CandidateDatabase internal constructor(
    val name: String,
    internal val previousName: String,
    internal val counts: Map<String, Int>,
)

class CandidateDatabaseBuilder(private val context: Context) {
    /** The caller quiesces live writes throughout build + switch; no password is persisted. */
    fun build(file: ByteArray, password: String, current: FineCoachDatabase,
              availableBytes: Long = context.getDatabasePath(FineCoachDatabaseFactory.DATABASE_NAME).parentFile!!.usableSpace): CandidateDatabase = synchronized(GenerationFiles.lock) {
        val header = FcbkCodec.inspect(file)
        if(!hasRestoreSpace(header.plaintextLength, availableBytes)) throw FcbkException(FcbkError.LIMIT_EXCEEDED)
        val frames = FcbkCodec.decode(file, password)
        val prepared = BackupInventoryMapper.prepare(frames)
        val inventory = withArchiveIdentity(prepared, current)
        val previous = GenerationFiles.currentName(context)
        check(current.openHelper.databaseName == context.getDatabasePath(previous).absolutePath) { "Live database does not match pointer" }
        val name = GenerationFiles.newName()
        val db = FineCoachDatabaseFactory.openNamed(context, name)
        try {
            BackupInventoryMapper.write(db, inventory)
            verifyDatabase(db, inventory.rows.mapValues { it.value.size })
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { check(it.moveToFirst() && it.getInt(0) == 0) { "Candidate checkpoint failed" } }
            db.close()
            FileOutputStream(context.getDatabasePath(name), true).use { it.fd.sync() }
            GenerationFiles.syncDirectory(context.getDatabasePath(name).parentFile!!)
            CandidateDatabase(name, previous, inventory.rows.mapValues { it.value.size })
        } catch (error: Exception) {
            db.close()
            // This generation has never been selected; deleting it cannot affect the live store.
            if(context.getDatabasePath(name).exists()) GenerationFiles.deleteGeneration(context, name)
            throw error
        }
    }

    private fun withArchiveIdentity(prepared: PreparedInventory, current: FineCoachDatabase): PreparedInventory {
        val existing = current.runInTransaction(Callable {
            val sql = current.openHelper.readableDatabase
            val settings = mutableMapOf<String, String>()
            sql.query("SELECT `key`, value FROM store_metadata WHERE `key` = 'archive.sourceID' OR `key` LIKE 'archive.studentID.%'").use { while(it.moveToNext()) settings[it.getString(0)] = it.getString(1) }
            sql.query("SELECT `key`, typedValue FROM backup_settings WHERE `key` = 'archive.sourceID' OR `key` LIKE 'archive.studentID.%'").use { while(it.moveToNext()) settings[it.getString(0)] = it.getString(1) }
            settings
        })
        val settings = prepared.rows.getValue("backup_settings")
        val present = settings.map { (it.getValue("key") as String).lowercase() }.toSet()
        val students = prepared.rows.getValue("students").map { it.getValue("id") as String }.toSet()
        val additions = existing.mapNotNull { (key, value) ->
            val canonical = key.lowercase()
            val relevant = canonical == "archive.sourceid" || canonical.startsWith("archive.studentid.") && canonical.removePrefix("archive.studentid.") in students
            val uuid = try { UUID.fromString(value).also { if(it.toString() != value.lowercase()) return@mapNotNull null } } catch (_: IllegalArgumentException) { return@mapNotNull null }
            if(!relevant || canonical in present) null else mapOf("key" to key, "typedValue" to uuid.toString().uppercase(), "schemaVersion" to 1L)
        }
        return PreparedInventory(prepared.rows + ("backup_settings" to (settings + additions)))
    }
}

internal fun verifyDatabase(db: FineCoachDatabase, expected: Map<String, Int>? = null) {
    val sql = db.openHelper.writableDatabase
    sql.query("PRAGMA quick_check").use { check(it.moveToFirst() && it.getString(0) == "ok" && !it.moveToNext()) { "Database integrity failed" } }
    sql.query("PRAGMA foreign_key_check").use { check(!it.moveToFirst()) { "Database references failed" } }
    expected?.forEach { (name, count) ->
        check(name in inventoryTables)
        sql.query("SELECT count(*) FROM `$name`").use { check(it.moveToFirst() && it.getInt(0) == count) { "Candidate count mismatch" } }
    }
    BackupInventoryMapper.collect(db)
}

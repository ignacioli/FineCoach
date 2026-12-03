// fictional-data: synthetic rows only; no record contents in assertion messages.
package com.ignacioli.finecoach

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.StudentID
import com.ignacioli.finecoach.storage.*
import com.ignacioli.finecoach.storage.repository.StudentRepository
import java.io.File
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomMigrationV5Tests {
    private fun run(action: (Context) -> Unit) {
        val worker = Executors.newSingleThreadExecutor()
        try { worker.submit(Callable {
            val c = ApplicationProvider.getApplicationContext<Context>()
            c.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
            try { action(c) } finally { c.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME) }
        }).get() } finally { worker.shutdownNow() }
    }
    private fun schema(version: Int) = JSONObject(File("schemas/com.ignacioli.finecoach.storage.FineCoachDatabase/$version.json").readText()).getJSONObject("database").getJSONArray("entities")
    private fun legacy(c: Context): Map<String, Int> {
        val file = c.getDatabasePath(FineCoachDatabaseFactory.DATABASE_NAME); file.parentFile!!.mkdirs()
        return SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema(4)
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i); val name = e.getString("tableName")
                db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", name))
                val indices = e.optJSONArray("indices") ?: org.json.JSONArray()
                for (j in 0 until indices.length()) db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
                for (n in 1..2) {
                    val id = UUID(0, n.toLong()).toString()
                    val fields = e.getJSONArray("fields")
                    val columns = (0 until fields.length()).map { fields.getJSONObject(it) }
                    val values: List<Any?> = columns.map { f ->
                        val column = f.getString("columnName")
                        when {
                            column == "studentID" -> id
                            !f.optBoolean("notNull", false) -> null
                            f.getString("affinity") == "INTEGER" -> 1
                            column == "displayName" -> "fictional-data"
                            column == "sex" -> "undisclosed"
                            column == "lifecycle" -> "active"
                            column == "state" -> "completed"
                            column == "ownerKind" -> "session"
                            column.endsWith("AtUTC") || column == "lastCheckpointUTC" -> "2026-10-09T08:00:00Z"
                            else -> id
                        }
                    }
                    db.execSQL("INSERT INTO `$name` (${columns.joinToString { "`${it.getString("columnName")}`" }}) VALUES (${columns.joinToString { "?" }})", values.toTypedArray())
                }
            }
            db.version = 4
            db.execSQL("INSERT INTO store_metadata VALUES ('archive.sourceID', ?)", arrayOf(UUID(0, 901).toString()))
            db.execSQL("INSERT INTO store_metadata VALUES (?, ?)", arrayOf("archive.studentID.${UUID(0, 1)}", UUID(0, 902).toString()))
            (0 until entities.length()).associate { entities.getJSONObject(it).getString("tableName") to 2 }
                .toMutableMap().apply { this["store_metadata"] = 4 }
        }
    }
    @Test fun allLegacyTablesKeepEveryRowAndNewSchemaMatchesRoomExport() = run { c ->
        val before = legacy(c)
        val db = FineCoachDatabaseFactory.create(c)
        try {
            val sql = db.openHelper.writableDatabase
            assertEquals(5, sql.version)
            sql.query("SELECT `key`, value FROM store_metadata WHERE `key` LIKE 'archive.%'").use { cursor ->
                var copied = 0
                while (cursor.moveToNext()) {
                    sql.query("SELECT typedValue, schemaVersion FROM backup_settings WHERE `key` = ?", arrayOf(cursor.getString(0))).use {
                        assertTrue(it.moveToFirst()); assertTrue(cursor.getString(1) == it.getString(0)); assertEquals(1L, it.getLong(1)); copied++
                    }
                }
                assertEquals(2, copied)
            }
            for ((table, count) in before) sql.query("SELECT count(*) FROM `$table`").use { it.moveToFirst(); assertEquals(count, it.getInt(0)) }
            // Opening Room performs its full column/index/FK validation against generated v5.
            val entities = schema(5)
            assertEquals(before.size + 2, entities.length())
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i); val expected = e.getJSONArray("fields")
                sql.query("PRAGMA table_info(`${e.getString("tableName")}`)").use { cursor ->
                    val actual = mutableMapOf<String, Pair<String, Int>>()
                    while(cursor.moveToNext()) actual[cursor.getString(1)] = cursor.getString(2) to cursor.getInt(3)
                    assertEquals(expected.length(), actual.size)
                    for (j in 0 until expected.length()) {
                        val f = expected.getJSONObject(j)
                        assertEquals(f.getString("affinity") to if(f.optBoolean("notNull", false)) 1 else 0, actual[f.getString("columnName")])
                    }
                }
            }
        } finally { db.close() }
    }
    @Test fun deletingStudentFollowsFr006AndRemovesReportsAndArchiveIdentity() = run { c ->
        legacy(c)
        val db = FineCoachDatabaseFactory.create(c)
        try {
            val sql = db.openHelper.writableDatabase
            sql.execSQL("DELETE FROM backup_settings")
            for (n in 1..2) {
                val id = UUID(0, n.toLong()).toString()
                sql.execSQL("INSERT INTO session_reports (id, sessionID, generatedForRevision, freshness, createdAtUTC, modules) VALUES (?, ?, '1', 'current', '2026-10-09T08:00:00Z', NULL)", arrayOf(id, id))
                sql.execSQL("INSERT INTO backup_settings VALUES (?, ?, 1)", arrayOf("archive.studentID.$id", id))
            }
            val studentA = UUID(0, 1).toString()
            val studentB = UUID(0, 2).toString()
            sql.execSQL("INSERT INTO session_reports (id, sessionID, generatedForRevision, freshness, createdAtUTC, modules) VALUES (?, ?, '2', 'stale', '2026-10-09T08:00:00Z', NULL)", arrayOf(UUID(0, 101).toString(), studentA))
            sql.execSQL("INSERT INTO backup_settings VALUES ('archive.sourceID', ?, 1)", arrayOf(UUID(0, 999).toString()))
            val entities = schema(5)
            val tables = (0 until entities.length()).map { entities.getJSONObject(it).getString("tableName") }
            fun snapshot() = tables.associateWith { table -> sql.query("SELECT * FROM `$table` ORDER BY rowid").use { cursor -> buildList {
                while(cursor.moveToNext()) {
                    val row = (0 until cursor.columnCount).map { if(cursor.isNull(it)) null else cursor.getString(it) }
                    add(row)
                }
            } } }
            val before = snapshot()
            val removed = setOf("students", "sessions", "session_training_focus", "session_exercises", "training_sets",
                "session_reports", "appointments", "recurrence_series", "body_measurements", "body_metric_definitions")
            // FR-006 retains billing/scalar rows. Existing S2/S3 scheduling/body deletion is unchanged.
            val expected = before.mapValues { (table, rows) -> rows.filterNot { row ->
                when {
                    table == "session_reports" -> row[1] == studentA
                    table == "backup_settings" || table == "store_metadata" -> row[0].equals("archive.studentID.$studentA", ignoreCase = true)
                    table in removed -> row[0] == studentA
                    else -> false
                }
            } }
            val result = runBlocking { StudentRepository(db, AppClock { Instant.parse("2026-10-09T08:00:00Z") }).delete(StudentID.fromUUID(UUID(0, 1)), "fictional-data") }
            assertTrue(result is ApplicationResult.Success)
            val after = snapshot()
            for (table in tables) {
                assertEquals(table, expected.getValue(table).size, after.getValue(table).size)
                assertTrue("Retained contents: $table", expected.getValue(table) == after.getValue(table))
                assertTrue("Student B contents: $table", before.getValue(table).filter { studentB in it } == after.getValue(table).filter { studentB in it })
            }
            assertTrue(after.getValue("session_reports").none { it[1] == studentA })
            assertTrue(after.getValue("backup_settings").none { it[0].equals("archive.studentID.$studentA", ignoreCase = true) })
            assertNull(db.s1Dao().findStudent(UUID(0, 1)))
            assertNotNull(db.s1Dao().findStudent(UUID(0, 2)))
        } finally { db.close() }
    }
}

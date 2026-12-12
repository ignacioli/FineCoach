package com.ignacioli.finecoach.storage.backup

import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.domain.body.BodyMetricKind
import com.ignacioli.finecoach.core.domain.body.BodyMetricLifecycle
import com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric
import com.ignacioli.finecoach.core.interop.fcbk.*
import com.ignacioli.finecoach.storage.FineCoachDatabase
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Callable
import java.text.Normalizer

internal typealias InventoryRow = Map<String, Any?>

/** Validated, fully materialized rows. No database is opened during preparation. */
class PreparedInventory internal constructor(internal val rows: Map<String, List<InventoryRow>>)

/** Explicit projections between the frozen FCBK payload and live Room tables (no shadow payload). */
object BackupInventoryMapper {
    private val sections = mapOf(2 to "students", 3 to "exercise_catalog", 4 to "exercise_preferences",
        5 to "exercise_name_claims", 6 to "sessions", 7 to "session_reports", 8 to "backup_settings",
        9 to "appointments", 10 to "recurrence_series", 11 to "course_packages", 12 to "credit_adjustments",
        13 to "training_templates", 14 to "session_sections", 15 to "body_metric_definitions", 16 to "body_measurements")
    private val booleans = setOf("durationNeedsReview", "isRetired", "isFavorite", "isHidden", "isAssisted", "isUnilateral", "isDetachedException", "reminderEnabled", "defaultReminderEnabled")
    private val dates = setOf("date", "startDate", "endDate", "localCalendarDay")
    private val times = setOf("startTime", "defaultStartTime")
    private val decimals = setOf("elapsedSeconds", "coachAdjustedDurationSeconds", "weightValue", "repetitionCount", "durationSeconds", "leftValue", "rightValue", "distanceValue", "speedValue", "resistanceValue", "value")
    private val wrappedTexts = setOf("displayName", "canonicalName", "normalizedName", "trainingGoal", "injuryNotes", "privateCoachNote", "phone", "wechatID", "alias", "displayNameSnapshot", "actionPrivateNote", "studentFacingSummary", "cancellationReason", "reasonText", "sourceID", "exerciseID")
    private fun normalized(value: String) = Normalizer.normalize(value.trim { it.isWhitespace() || Character.isSpaceChar(it) }, Normalizer.Form.NFC)
    private fun sameUUID(a: JsonValue?, b: JsonValue?) = a != null && b != null && CanonicalJsonWire.decodeFcbkUuid(a) == CanonicalJsonWire.decodeFcbkUuid(b)
    private fun uuidColumn(table: String, column: String): Boolean = when(column) {
        "id" -> table != "exercise_catalog"
        "studentID", "sessionID", "sessionExerciseID", "templateID", "templateExerciseID", "packageID", "appointmentID", "linkedSessionID", "linkedAppointmentID", "seriesID", "sectionID", "metricID", "ownerID" -> !(table == "exercise_name_claims" && column == "ownerID")
        "key" -> table == "active_session_pointers"
        else -> false
    }
    private fun invalid(): Nothing = throw FcbkException(FcbkError.INVALID_STATE)
    private fun canonical(value: JsonValue) = CanonicalJsonEncoder.encodeToUtf8Bytes(value, CanonicalJsonProfile.FCBK)
    private fun obj(values: Map<String, JsonValue>) = JsonObject.fromMap(values.filterValues { it != JsonNull })
    private fun JsonObject.changed(vararg pairs: Pair<String, JsonValue>) = obj(entries + pairs)
    private fun JsonObject.without(vararg keys: String) = obj(entries - keys.toSet())
    private fun JsonObject.array(name: String) = (this[name] as? JsonArray)?.elements?.map { it as? JsonObject ?: invalid() } ?: invalid()
    private fun date(value: JsonObject): String = LocalDate.of(value.requireInt("year"), value.requireInt("month"), value.requireInt("day")).toString()
    private fun date(value: String): JsonObject = LocalDate.parse(value).let { JsonObject.of("year" to JsonNumber.of(it.year), "month" to JsonNumber.of(it.monthValue), "day" to JsonNumber.of(it.dayOfMonth)) }
    private fun time(value: JsonObject) = LocalTime.of(value.requireInt("hour"), value.requireInt("minute")).toString()
    private fun time(value: String): JsonObject = LocalTime.parse(value).let { JsonObject.of("hour" to JsonNumber.of(it.hour), "minute" to JsonNumber.of(it.minute)) }

    fun prepare(frames: List<InteropFrame>): PreparedInventory {
        try {
            // Revalidate manifest, schema, limits and every nested field before materializing rows.
            val valid = FcbkCodec.decodePayload(FcbkCodec.plaintext(frames))
            val rows = inventoryTables.keys.associateWith { mutableListOf<InventoryRow>() }
            fun add(table: String, value: JsonObject) {
                val definition = inventoryTables.getValue(table)
                rows.getValue(table).add(definition.columns.associate { column ->
                    val v = value[column.name]
                    val stored: Any? = when {
                        v == null || v == JsonNull -> if (column.required) invalid() else null
                        uuidColumn(table, column.name) -> UUID.fromString((v as JsonString).value).toString()
                        column.name in booleans -> if ((v as JsonBool).value) 1L else 0L
                        column.name in dates -> date(v as JsonObject)
                        column.name in times -> time(v as JsonObject)
                        column.name == "trainingFocus" -> (v as JsonArray).elements.distinct().joinToString(",") { (it as JsonString).value }
                        column.name == "modules" -> canonical(obj((v as JsonObject).entries.filterKeys { it in setOf("includeStudentDisplayName", "studentDisplayNameOverride", "includeDate", "includeExercisesAndSets", "includeDuration", "includeTrainingFocus", "includeStudentFacingSummary", "includeTrainingVolume") })).toString(Charsets.UTF_8)
                        column.integer -> (v as JsonNumber).toLongOrNull() ?: invalid()
                        v is JsonNumber -> v.canonicalText
                        column.name.endsWith("AtUTC") || column.name == "lastCheckpointUTC" -> CanonicalJsonWire.decodeFcbkInstant(v).toString()
                        column.name in decimals -> CanonicalJsonWire.decodeDecimal(v).canonicalString
                        column.name in wrappedTexts || column.name == "name" || column.name == "id" && table == "exercise_catalog" || column.name == "ownerID" && table == "exercise_name_claims" -> normalized((v as JsonString).value)
                        else -> (v as JsonString).value
                    }
                    column.name to stored
                })
            }
            for (frame in valid.drop(1)) {
                val value = frame.value(CanonicalJsonProfile.FCBK)
                val table = sections.getValue(frame.section)
                when(frame.section) {
                    6 -> {
                        val session = value.requireObject("session")
                        add(table, session.changed("appointmentID" to (value["appointmentID"] ?: JsonNull)))
                        for (focus in (session["trainingFocus"] as JsonArray).elements.distinct()) add("session_training_focus", JsonObject.of("sessionID" to session["id"]!!, "bodyPart" to focus))
                        for (exercise in session.array("exercises")) {
                            if (!sameUUID(exercise["sessionID"], session["id"])) invalid()
                            add("session_exercises", exercise)
                            for (set in exercise.array("sets")) {
                                if (!sameUUID(set["sessionExerciseID"], exercise["id"])) invalid()
                                add("training_sets", set)
                            }
                        }
                    }
                    7 -> add(table, value.requireObject("report").changed("modules" to (value["modules"] ?: JsonNull)))
                    10 -> {
                        val termination = value.requireObject("termination")
                        val end = termination.optionalObject("endDate")?.get("_0")
                        val repeat = termination.optionalObject("repeatCount")?.get("_0")
                        if ((end == null) == (repeat == null)) invalid()
                        add(table, value.changed("endDate" to (end ?: JsonNull), "repeatCount" to (repeat ?: JsonNull)))
                    }
                    13 -> {
                        val template = value.requireObject("template")
                        add(table, template.changed("revision" to JsonString("1")))
                        for (focus in (template["trainingFocus"] as JsonArray).elements.distinct()) add("template_training_focus", JsonObject.of("templateID" to template["id"]!!, "bodyPart" to focus))
                        for (exercise in value.array("exercises")) {
                            if (!sameUUID(exercise["templateID"], template["id"])) invalid()
                            add("template_exercises", exercise)
                            exercise.array("plannedSets").forEachIndexed { index, set -> add("template_planned_sets", set.changed("templateExerciseID" to exercise["id"]!!, "position" to JsonNumber.of(index))) }
                        }
                    }
                    3 -> add(table, value.changed("normalizedName" to value["canonicalName"]!!, "isRetired" to (value["isRetired"]?.takeUnless { it == JsonNull } ?: JsonBool(false))))
                    else -> add(table, value)
                }
            }
            for ((table, key, state) in listOf(Triple("sessions", "state", "inProgress"), Triple("course_packages", "status", "active"))) {
                val active = rows.getValue(table).filter { it[key] == state }
                if (active.groupBy { it["studentID"] }.any { it.value.size > 1 }) invalid()
                active.forEach { row -> if(table == "sessions") rows.getValue("active_session_pointers").add(mapOf("key" to row["studentID"], "sessionID" to row["id"]))
                    else rows.getValue("active_package_claims").add(mapOf("studentID" to row["studentID"], "packageID" to row["id"])) }
            }
            // Built-in metrics are never exported (iOS rejects them), yet measurements reference them. Re-seed any
            // missing built-in row so references resolve and restored stores carry the same rows as a fresh install.
            val metrics = rows.getValue("body_metric_definitions")
            val seededAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()
            for (builtIn in BuiltInBodyMetric.entries) if (metrics.none { it["id"] == builtIn.id.toString() }) metrics.add(mapOf(
                "id" to builtIn.id.toString(), "studentID" to null, "kind" to BodyMetricKind.builtIn.name, "name" to normalized(builtIn.displayName),
                "unitRuleKind" to builtIn.rule.name, "currentUnit" to builtIn.canonicalUnit, "lifecycle" to BodyMetricLifecycle.active.name,
                "createdAtUTC" to seededAt, "updatedAtUTC" to seededAt))
            for ((name, definition) in inventoryTables) {
                val all = rows.getValue(name)
                if (all.map { row -> definition.key.map { row[it] } }.toSet().size != all.size) invalid()
                for ((column, target) in definition.references) for (row in all) {
                    val id = row[column] ?: continue
                    if (rows.getValue(target).none { it["id"] == id }) invalid()
                }
            }
            fun references(table: String, column: String, target: String) {
                for (row in rows.getValue(table)) row[column]?.let { id -> if(rows.getValue(target).none { it["id"] == id }) invalid() }
            }
            references("sessions", "appointmentID", "appointments")
            // S2-D07/iOS: billing UUIDs and section owners can be historical scalar residue.
            // They are not live relationships; real Room FKs above still fail closed.
            val unique = mapOf("session_exercises" to listOf("sessionID", "orderIndex"), "training_sets" to listOf("sessionExerciseID", "orderIndex"), "template_exercises" to listOf("templateID", "orderIndex"), "session_sections" to listOf("ownerKind", "ownerID", "orderIndex"), "body_measurements" to listOf("studentID", "metricID", "localCalendarDay"), "credit_adjustments" to listOf("sourceEventKey"))
            for ((table, columns) in unique) {
                val keys = rows.getValue(table).map { row -> columns.map { row[it] } }
                if(keys.distinct().size != keys.size) invalid()
            }
            for (table in listOf("session_exercises", "template_exercises")) for (exercise in rows.getValue(table)) {
                exercise["sectionID"]?.let { id ->
                    val section = rows.getValue("session_sections").singleOrNull { it["id"] == id } ?: invalid()
                    if(section["ownerID"] != exercise[if(table == "session_exercises") "sessionID" else "templateID"]) invalid()
                }
            }
            for (measurement in rows.getValue("body_measurements")) {
                val metric = rows.getValue("body_metric_definitions").single { it["id"] == measurement["metricID"] }
                if(metric["studentID"] != null && metric["studentID"] != measurement["studentID"]) invalid()
            }
            return PreparedInventory(rows.mapValues { it.value.toList() })
        } catch (e: FcbkException) { throw e }
        catch (_: Exception) { invalid() }
    }

    /** Only an empty candidate is accepted; live databases cannot be overwritten through this API. */
    fun write(database: FineCoachDatabase, inventory: PreparedInventory) {
        database.runInTransaction(Callable {
            val sql = database.openHelper.writableDatabase
            for (name in inventoryTables.keys) sql.query("SELECT count(*) FROM `$name`").use { c -> c.moveToFirst(); if(c.getLong(0) != 0L) invalid() }
            // Existing S2-D07 backups can retain ledger UUIDs after their Appointment was deleted.
            // Only this empty candidate transaction bypasses the live insertion guard.
            sql.execSQL("DROP TRIGGER IF EXISTS credit_adjustments_appointment_insert")
            val order = listOf("students", "exercise_catalog", "exercise_preferences", "exercise_name_claims", "course_packages", "recurrence_series", "appointments", "sessions", "credit_adjustments", "active_session_pointers", "active_package_claims", "session_training_focus", "session_exercises", "training_sets", "training_templates", "template_training_focus", "template_exercises", "template_planned_sets", "session_sections", "body_metric_definitions", "body_measurements", "session_reports", "backup_settings")
            for (name in order) {
                val columns = inventoryTables.getValue(name).columns.map { it.name }
                for (row in inventory.rows.getValue(name)) {
                    val values = columns.map { column -> if(name == "appointments" && column == "linkedSessionID") null else row[column] }
                    sql.execSQL("INSERT INTO `$name` (${columns.joinToString { "`$it`" }}) VALUES (${columns.joinToString { "?" }})", values.toTypedArray())
                }
            }
            for (row in inventory.rows.getValue("appointments")) row["linkedSessionID"]?.let { sql.execSQL("UPDATE appointments SET linkedSessionID = ? WHERE id = ?", arrayOf(it, row["id"])) }
            com.ignacioli.finecoach.storage.migration.installAppointmentIntegrity(sql)
            sql.query("PRAGMA foreign_key_check").use { if(it.moveToFirst()) invalid() }
            for ((name, rows) in inventory.rows) sql.query("SELECT count(*) FROM `$name`").use { it.moveToFirst(); if(it.getInt(0) != rows.size) invalid() }
        })
    }

    fun collect(database: FineCoachDatabase): List<InteropFrame> = database.runInTransaction(Callable {
        val sql = database.openHelper.readableDatabase
        val rows = inventoryTables.mapValues { (_, definition) ->
            sql.query("SELECT * FROM `${definition.name}` ORDER BY ${definition.key.joinToString { "`$it`" }}").use { c -> buildList<JsonObject> {
                while(c.moveToNext()) add(obj(definition.columns.associate { column ->
                    val index = c.getColumnIndexOrThrow(column.name)
                    val value = if(c.isNull(index)) JsonNull else {
                        val raw = c.getString(index)
                        when {
                            uuidColumn(definition.name, column.name) -> JsonString(UUID.fromString(raw).toString().uppercase(Locale.ROOT))
                            column.name in booleans -> { if(raw !in listOf("0", "1")) invalid(); JsonBool(raw == "1") }
                            column.name in dates -> date(raw)
                            column.name in times -> time(raw)
                            column.name == "trainingFocus" -> JsonArray(raw.split(',').filter { it.isNotEmpty() }.map(::JsonString))
                            column.name == "modules" -> CanonicalJsonDecoder.decode(raw.toByteArray(), CanonicalJsonProfile.FCBK)
                            column.integer || column.name in setOf("revision", "generatedForRevision") -> JsonNumber.of(raw.toBigInteger())
                            column.name.endsWith("AtUTC") || column.name == "lastCheckpointUTC" -> JsonString(Instant.parse(raw).truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString())
                            else -> JsonString(raw)
                        }
                    }
                    column.name to value
                }))
            } }
        }
        // Only custom metrics are exchanged; built-in definitions are seeded locally by each app.
        val exportable = rows + ("body_metric_definitions" to rows.getValue("body_metric_definitions").filter { it["kind"] == JsonString(BodyMetricKind.custom.name) })
        fun children(table: String, column: String, id: JsonValue) = rows.getValue(table).filter { it[column] == id }
        fun focus(table: String, column: String, id: JsonValue) = JsonArray(children(table, column, id).map { it["bodyPart"]!! })
        val frames = mutableListOf<InteropFrame>()
        for ((section, table) in sections) for (row in exportable.getValue(table)) {
            val value = when(section) {
                6 -> {
                    val exercises = children("session_exercises", "sessionID", row["id"]!!).sortedBy { it.requireNumber("orderIndex").toLongOrNull() }.map { exercise ->
                        exercise.changed("sets" to JsonArray(children("training_sets", "sessionExerciseID", exercise["id"]!!).sortedBy { it.requireNumber("orderIndex").toLongOrNull() }))
                    }
                    obj(mapOf("session" to row.without("appointmentID", "creditSettlementNote").changed("trainingFocus" to focus("session_training_focus", "sessionID", row["id"]!!), "exercises" to JsonArray(exercises)), "appointmentID" to (row["appointmentID"] ?: JsonNull)))
                }
                7 -> obj(mapOf("report" to row.without("modules"), "modules" to (row["modules"] ?: JsonNull)))
                10 -> {
                    val termination = row["endDate"]?.let { JsonObject.of("endDate" to JsonObject.of("_0" to it)) }
                        ?: JsonObject.of("repeatCount" to JsonObject.of("_0" to row["repeatCount"]!!))
                    row.without("endDate", "repeatCount").changed("termination" to termination)
                }
                13 -> {
                    val exercises = children("template_exercises", "templateID", row["id"]!!).sortedBy { it.requireNumber("orderIndex").toLongOrNull() }.map { exercise ->
                        val sets = children("template_planned_sets", "templateExerciseID", exercise["id"]!!).sortedBy { it.requireNumber("position").toLongOrNull() }.map { it.without("templateExerciseID", "position") }
                        exercise.changed("plannedSets" to JsonArray(sets))
                    }
                    JsonObject.of("template" to row.without("revision").changed("trainingFocus" to focus("template_training_focus", "templateID", row["id"]!!)), "exercises" to JsonArray(exercises))
                }
                else -> row
            }
            frames += InteropFrame(section, canonical(value))
        }
        val counts = linkedMapOf<String, JsonValue>("payloadSchemaVersion" to JsonNumber.of(3), "recordCount" to JsonNumber.of(frames.size + 1))
        val names = mapOf(2 to "student", 3 to "exercise", 6 to "session", 7 to "report", 8 to "setting", 9 to "appointment", 10 to "recurrenceSeries", 11 to "coursePackage", 12 to "creditAdjustment", 13 to "trainingTemplate", 14 to "sessionSection", 15 to "bodyMetric", 16 to "bodyMeasurement")
        for ((section, name) in names) counts[name + "Count"] = JsonNumber.of(frames.count { it.section == section })
        for ((name, table) in mapOf("sessionExercise" to "session_exercises", "set" to "training_sets", "templateExercise" to "template_exercises")) counts[name + "Count"] = JsonNumber.of(rows.getValue(table).size)
        val result = listOf(InteropFrame(1, canonical(JsonObject.fromMap(counts)))) + frames
        prepare(result) // Export also refuses corrupt/orphaned live rows.
        result
    })
}

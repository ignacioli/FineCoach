package com.ignacioli.finecoach.core.archive

import com.ignacioli.finecoach.storage.FineCoachDatabase
import com.ignacioli.finecoach.core.application.LoadedExerciseCatalog
import com.ignacioli.finecoach.core.domain.common.StableExerciseID
import java.time.Instant
import java.time.ZoneId
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import java.util.concurrent.Callable

/** Reads explicit columns only, within one consistent Room transaction. */
class ArchiveSourceReader(private val db: FineCoachDatabase, private val catalog: LoadedExerciseCatalog, private val zone: ZoneId) {
    private fun rows(sql: String, vararg args: String): List<Map<String,String?>> = db.openHelper.readableDatabase.query(sql,args).use { c ->
        buildList { while(c.moveToNext()) add(c.columnNames.associateWith { name -> val i=c.getColumnIndexOrThrow(name); if(c.isNull(i)) null else c.getString(i) }) }
    }
    fun read(student: String): ArchiveSource = db.runInTransaction(Callable {
        val person=rows("SELECT displayName,sex FROM students WHERE id = ?",student).single()
        val sessions=rows("SELECT id,completedAtUTC,elapsedSeconds,coachAdjustedDurationSeconds,studentFacingSummary FROM sessions WHERE studentID = ? AND state = 'completed' ORDER BY completedAtUTC,rowid",student).map { s ->
            val id=s.getValue("id")!!
            val completed=Instant.parse(s.getValue("completedAtUTC"))
            val sections=rows("SELECT id,name FROM session_sections WHERE ownerID = ? AND ownerKind = 'session' ORDER BY orderIndex",id)
            val exercises=rows("SELECT id,sourceKind,sourceID,displayNameSnapshot,recordModeSnapshot,sectionID FROM session_exercises WHERE sessionID = ? ORDER BY orderIndex",id)
            fun exercise(e: Map<String,String?>): ArchiveExercise {
                val sets=rows("SELECT unit,side,weightValue,repetitionCount,durationSeconds,leftValue,rightValue,distanceValue,speedValue,resistanceValue FROM training_sets WHERE sessionExerciseID = ? AND state = 'completed' ORDER BY orderIndex",e.getValue("id")!!).map { v ->
                    fun decimal(k:String)=v[k]?.let { BigDecimal(it).stripTrailingZeros().toPlainString() }
                    ArchiveSet(v.getValue("unit")!!,v.getValue("side")!!,decimal("weightValue"),decimal("repetitionCount"),decimal("durationSeconds"),decimal("leftValue"),decimal("rightValue"),decimal("distanceValue"),decimal("speedValue"),decimal("resistanceValue"))
                }
                val stable=e["sourceID"]
                val record=stable?.let { key -> catalog.records.firstOrNull { it.exerciseID.value == key } }
                val metadata=stable?.let { catalog.metadata[StableExerciseID.parse(it)] }
                val provenance=record?.provenanceRef?.let(catalog.provenance::get)
                val facts=if(metadata != null && provenance != null) ArchiveCatalog(listOf(metadata.primaryMuscleGroup),metadata.secondaryMuscleGroups,metadata.equipmentClass,archiveSourceName(provenance.sourceIdentifier,provenance.authorOrOwner),provenance.licenseIdentifier,provenance.licenseText) else null
                val assisted=stable?.let { rows("SELECT isAssisted FROM exercise_preferences WHERE exerciseID = ?",it).firstOrNull()?.get("isAssisted") == "1" } ?: false
                return ArchiveExercise(stable,when(e["sourceKind"]) { "builtIn" -> "builtIn"; "custom" -> "custom"; else -> "oneOff" },assisted,e.getValue("displayNameSnapshot")!!,facts,e.getValue("recordModeSnapshot")!!,sets)
            }
            val groups=mutableListOf<ArchiveSection>()
            var previous: String? = null
            for(row in exercises) {
                val projected=exercise(row)
                if(projected.sets.isEmpty()) continue
                val sectionID=row["sectionID"]
                val name=sectionID?.let { key -> sections.single { it["id"]==key }["name"] }
                if(groups.isEmpty() || sectionID != previous) groups += ArchiveSection(name,listOf(projected))
                else groups[groups.lastIndex]=groups.last().copy(exercises=groups.last().exercises+projected)
                previous=sectionID
            }
            val focus=rows("SELECT bodyPart FROM session_training_focus WHERE sessionID = ?",id).map { it.getValue("bodyPart")!! }.toSet()
            ArchiveSession(completed,completed.atZone(zone).toLocalDate().toString(),BigDecimal(s["coachAdjustedDurationSeconds"] ?: s.getValue("elapsedSeconds")!!).divide(BigDecimal(60),0,RoundingMode.HALF_UP).intValueExact().coerceAtLeast(1),
                listOf("chest","shoulders","back","thighs","calves","arms","glutes","core").filter { it in focus },s["studentFacingSummary"]?.takeIf { it.isNotBlank() },groups)
        }
        val metrics=rows("SELECT id,kind,name,currentUnit FROM body_metric_definitions WHERE studentID IS NULL OR studentID = ? ORDER BY createdAtUTC,id",student).mapNotNull { m ->
            val values=rows("SELECT localCalendarDay,value,enteredUnit FROM body_measurements WHERE studentID = ? AND metricID = ? ORDER BY localCalendarDay,id",student,m.getValue("id")!!).map { v -> ArchiveMeasurement(v.getValue("localCalendarDay")!!,BigDecimal(v.getValue("value")).stripTrailingZeros().toPlainString(),v.getValue("enteredUnit")!!) }
            if(values.isEmpty()) null else ArchiveMetric(m.getValue("id")!!,if(m["kind"]=="custom") "custom" else com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric.entries.single { it.id.toString()==m["id"] }.name,m["name"].takeIf { m["kind"] == "custom" },m["currentUnit"].takeIf { m["kind"] == "custom" },values)
        }
        ArchiveSource(ArchiveStudent(person.getValue("displayName")!!,person.getValue("sex")!!),sessions,metrics.sortedBy { metric -> com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric.entries.indexOfFirst { it.name==metric.kind }.takeIf { it>=0 } ?: Int.MAX_VALUE })
    })
    fun identity(student: String): ArchiveIdentity = db.runInTransaction(Callable {
        check(rows("SELECT id FROM students WHERE id = ?",student).size == 1)
        fun get(key:String): UUID {
            val values=rows("SELECT typedValue FROM backup_settings WHERE `key` = ? COLLATE NOCASE",key); require(values.size<=1) { "Duplicate archive identity" }; val existing=values.singleOrNull()?.get("typedValue")
            if(existing != null) return UUID.fromString(existing).also { require(it.toString().equals(existing,ignoreCase=true)) { "Invalid archive identity" } }
            val id=UUID.randomUUID()
            db.openHelper.writableDatabase.execSQL("INSERT INTO backup_settings (`key`,typedValue,schemaVersion) VALUES (?,?,1)",arrayOf(key,id.toString().uppercase()))
            return id
        }
        ArchiveIdentity(get("archive.sourceID"),get("archive.studentID.${UUID.fromString(student).toString().uppercase()}"))
    })
}

/** Swift split(separator: ":", maxSplits: 1) omits empty subsequences by default. */
internal fun archiveSourceName(sourceIdentifier: String, authorOrOwner: String): String =
    sourceIdentifier.trimStart(':').substringBefore(':').ifEmpty { authorOrOwner }

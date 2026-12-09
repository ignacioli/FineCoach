package com.ignacioli.finecoach.core.archive

import android.content.Context
import androidx.annotation.StringRes
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.domain.common.EquipmentClass
import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.interop.fcbk.InteropFrame
import com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

// Only allowlisted values can cross this boundary. Coach identifiers are numbering inputs only.
data class ArchiveStudent(val displayName: String, val sex: String)
data class ArchiveCatalog(val primaryMuscles: List<String>, val secondaryMuscles: List<String>, val equipment: String,
    val sourceName: String, val licenseName: String, val licenseText: String)
data class ArchiveSet(val unit: String, val side: String, val weightValue: String? = null, val repetitionCount: String? = null,
    val durationSeconds: String? = null, val leftValue: String? = null, val rightValue: String? = null,
    val distanceValue: String? = null, val speedValue: String? = null, val resistanceValue: String? = null)
data class ArchiveExercise(val identity: String?, val kind: String, val isAssisted: Boolean, val name: String,
    val catalog: ArchiveCatalog?, val recordMode: String, val sets: List<ArchiveSet>)
data class ArchiveSection(val name: String?, val exercises: List<ArchiveExercise>)
data class ArchiveSession(val completedAtUTC: Instant, val localDate: String, val durationMinutes: Int,
    val trainingFocus: List<String>, val summary: String?, val sections: List<ArchiveSection>)
data class ArchiveMeasurement(val localDay: String, val value: String, val enteredUnit: String)
data class ArchiveMetric(val identity: String, val kind: String, val name: String?, val unit: String?, val measurements: List<ArchiveMeasurement>)
data class ArchiveSource(val student: ArchiveStudent, val sessions: List<ArchiveSession>, val bodyMetrics: List<ArchiveMetric>)
data class ArchiveIdentity(val sourceID: UUID, val studentArchiveID: UUID)

enum class ArchiveModule(
    @StringRes val titleRes: Int,
    @StringRes val exportTitleRes: Int = titleRes,
) {
    displayName(R.string.archive_module_display_name, R.string.archive_export_module_display_name),
    sex(R.string.archive_module_sex),
    trainingRecords(R.string.archive_module_training_records),
    trends(R.string.archive_module_trends),
    summaries(R.string.archive_module_summaries),
    exerciseInfo(R.string.archive_module_exercise_info),
    bodyData(R.string.archive_module_body_data);

    fun localizedTitle(context: Context): String = context.getString(titleRes)

    fun localizedExportTitle(context: Context): String = context.getString(exportTitleRes)
}
data class ArchiveSelection(val selected: Set<ArchiveModule> = ArchiveModule.entries.toSet(), val metrics: Set<String>? = null) {
    fun effective(source: ArchiveSource): Set<ArchiveModule> = selected.filterTo(linkedSetOf()) {
        when (it) {
            ArchiveModule.displayName -> source.student.displayName.isNotEmpty()
            ArchiveModule.sex -> source.student.sex != "undisclosed"
            ArchiveModule.trainingRecords -> source.sessions.isNotEmpty()
            ArchiveModule.trends, ArchiveModule.exerciseInfo -> ArchiveModule.trainingRecords in selected && source.sessions.isNotEmpty()
            ArchiveModule.summaries -> source.sessions.any { s -> !s.summary.isNullOrBlank() }
            ArchiveModule.bodyData -> source.bodyMetrics.any { m -> m.measurements.isNotEmpty() && (metrics == null || m.identity in metrics) }
        }
    }
    fun toggle(module: ArchiveModule) = copy(selected = if (module in selected) selected - module else selected + module)
}

object ArchiveProjection {
    private fun text(value: String?) = value?.let(::JsonString)
    private fun obj(vararg pairs: Pair<String, JsonValue?>) = JsonObject.fromMap(pairs.mapNotNull { (k,v) -> v?.let { k to it } }.toMap())
    private fun array(values: List<String>) = JsonArray(values.map(::JsonString))
    private fun wire(at: Instant) = CanonicalJsonWire.encodeFcpaInstant(at)
    fun frames(source: ArchiveSource, selection: ArchiveSelection, identity: ArchiveIdentity, now: Instant): List<InteropFrame> {
        val modules = selection.effective(source)
        require(modules.isNotEmpty()) { "Empty archive selection" }
        val content = mutableListOf<InteropFrame>()
        fun add(section: Int, value: JsonObject) { content += InteropFrame(section, CanonicalJsonEncoder.encodeToUtf8Bytes(value, CanonicalJsonProfile.FCPA)) }
        if (ArchiveModule.displayName in modules || ArchiveModule.sex in modules) add(2, obj(
            "displayName" to text(source.student.displayName.takeIf { ArchiveModule.displayName in modules }),
            "sex" to text(source.student.sex.takeIf { ArchiveModule.sex in modules })))
        val ordered = source.sessions.sortedBy { it.completedAtUTC }
        val numbered = mutableListOf<ArchiveExercise>()
        val stable = mutableMapOf<String, Int>()
        fun number(e: ArchiveExercise): String {
            val index = e.identity?.let(stable::get) ?: numbered.size.also { i -> e.identity?.let { stable[it] = i }; numbered += e }
            numbered[index] = e
            return "e${index + 1}"
        }
        fun set(s: ArchiveSet) = obj("unit" to text(s.unit), "side" to text(s.side), "weightValue" to text(s.weightValue),
            "repetitionCount" to text(s.repetitionCount), "durationSeconds" to text(s.durationSeconds), "leftValue" to text(s.leftValue),
            "rightValue" to text(s.rightValue), "distanceValue" to text(s.distanceValue), "speedValue" to text(s.speedValue), "resistanceValue" to text(s.resistanceValue))
        val sessions = if (ArchiveModule.trainingRecords in modules) ordered.mapIndexed { i,s -> obj(
            "key" to text("s${i+1}"), "localDate" to text(s.localDate), "completedAtUTC" to wire(s.completedAtUTC),
            "durationMinutes" to JsonNumber.of(s.durationMinutes), "trainingFocus" to array(s.trainingFocus),
            "sections" to JsonArray(s.sections.map { group -> obj("name" to text(group.name), "exercises" to JsonArray(group.exercises.map { e ->
                obj("exerciseKey" to text(number(e)), "recordMode" to text(e.recordMode), "sets" to JsonArray(e.sets.map(::set)))
            })) })) } else emptyList()
        numbered.forEachIndexed { i,e ->
            val info = ArchiveModule.exerciseInfo in modules
            add(3, obj("key" to text("e${i+1}"), "placeholderNumber" to JsonNumber.of(i+1), "kind" to text(e.kind), "isAssisted" to JsonBool(e.isAssisted),
                "name" to text(e.name.takeIf { info }), "primaryMuscles" to if(info) array(e.catalog?.primaryMuscles.orEmpty()) else null,
                "secondaryMuscles" to if(info) array(e.catalog?.secondaryMuscles.orEmpty()) else null,
                "equipment" to text(if(info) e.catalog?.equipment ?: EquipmentClass.other.zhLabel else null)))
        }
        sessions.forEach { add(4,it) }
        if(ArchiveModule.summaries in modules) ordered.forEachIndexed { i,s -> s.summary?.takeIf { it.isNotBlank() }?.let {
            add(5,obj("localDate" to text(s.localDate), "sessionKey" to text("s${i+1}".takeIf { ArchiveModule.trainingRecords in modules }), "text" to text(it)))
        } }
        val metrics = if(ArchiveModule.bodyData in modules) source.bodyMetrics.filter { it.measurements.isNotEmpty() && (selection.metrics == null || it.identity in selection.metrics) } else emptyList()
        metrics.forEachIndexed { i,m -> add(6,obj("key" to text("m${i+1}"), "kind" to text(m.kind), "name" to text(m.name), "unit" to text(m.unit))) }
        metrics.forEachIndexed { i,m -> m.measurements.forEach { v -> add(7,obj("metricKey" to text("m${i+1}"), "localDay" to text(v.localDay), "value" to text(v.value), "enteredUnit" to text(v.enteredUnit))) } }
        val attributed = numbered.withIndex().filter { it.value.kind == "builtIn" && it.value.catalog != null }
        if(ArchiveModule.exerciseInfo in modules && attributed.isNotEmpty()) {
            val facts = attributed.map { it.value.catalog!! }
            val licenses = facts.map { it.licenseName }.distinct().sorted()
            add(8,obj("sourceName" to text(facts.map { it.sourceName }.distinct().sorted().joinToString(", ")),
                "licenseName" to text(licenses.joinToString(" / ")), "licenseText" to text(licenses.joinToString("\n") { name -> facts.first { it.licenseName == name }.licenseText }),
                "exerciseKeys" to array(attributed.map { "e${it.index+1}" })))
        }
        val manifest = obj("sourceID" to text(identity.sourceID.toString().uppercase()), "studentArchiveID" to text(identity.studentArchiveID.toString().uppercase()),
            "snapshotAtUTC" to wire(now), "modules" to JsonObject.fromMap(ArchiveModule.entries.associate { it.name to JsonBool(it in modules) }),
            "counts" to JsonObject.fromMap(listOf("student","exercise","session","summary","bodyMetric","bodyMeasurement","attribution").mapIndexed { i,n -> n to JsonNumber.of(content.count { it.section == i+2 }) }.toMap()))
        val result = listOf(InteropFrame(1,CanonicalJsonEncoder.encodeToUtf8Bytes(manifest,CanonicalJsonProfile.FCPA))) + content
        FcpaCodec.decodePayload(FcpaCodec.plaintext(result),result.size.toLong())
        return result
    }
    fun fileName(now: Instant, zone: ZoneId, locale: Locale = Locale.getDefault()): String =
        "${LocaleDateFormatting.archiveFilePrefix(locale)}${DateTimeFormatter.ofPattern("uuuuMMdd-HHmm", Locale.ROOT).withZone(zone).format(now)}.fcarchive"
}

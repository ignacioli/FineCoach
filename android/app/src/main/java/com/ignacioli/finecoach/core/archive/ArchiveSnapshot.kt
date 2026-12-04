package com.ignacioli.finecoach.core.archive

import com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric
import com.ignacioli.finecoach.core.domain.common.BodyPart
import com.ignacioli.finecoach.core.domain.common.MeasurementUnit
import com.ignacioli.finecoach.core.domain.common.RecordMode
import com.ignacioli.finecoach.core.domain.common.SetSide
import com.ignacioli.finecoach.core.domain.training.DecimalValue
import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.interop.fcbk.InteropFrame
import com.ignacioli.finecoach.core.interop.fcbk.requireArrayValue
import com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec
import com.ignacioli.finecoach.core.interop.fcpa.FcpaError
import com.ignacioli.finecoach.core.interop.fcpa.FcpaException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class ArchiveCounts(
    val student: Int,
    val exercise: Int,
    val session: Int,
    val summary: Int,
    val bodyMetric: Int,
    val bodyMeasurement: Int,
    val attribution: Int,
)

data class ArchiveManifest(
    val sourceID: UUID,
    val studentArchiveID: UUID,
    val snapshotAtUTC: Instant,
    val modules: Set<ArchiveModule>,
    val counts: ArchiveCounts,
)

data class ArchiveStudentInfo(
    val displayName: String?,
    val sex: String?,
)

enum class ArchivedExerciseKind { builtIn, custom, oneOff }

data class ArchivedExerciseInfo(
    val name: String,
    val primaryMuscles: List<String>,
    val secondaryMuscles: List<String>,
    val equipment: String,
)

data class ArchivedExercise(
    val key: String,
    val placeholderNumber: Int,
    val kind: ArchivedExerciseKind,
    val isAssisted: Boolean,
    val info: ArchivedExerciseInfo?,
)

data class ArchivedSet(
    val unit: MeasurementUnit,
    val side: SetSide,
    val weightValue: DecimalValue? = null,
    val repetitionCount: DecimalValue? = null,
    val durationSeconds: DecimalValue? = null,
    val leftValue: DecimalValue? = null,
    val rightValue: DecimalValue? = null,
    val distanceValue: DecimalValue? = null,
    val speedValue: DecimalValue? = null,
    val resistanceValue: DecimalValue? = null,
)

data class ArchivedSessionExercise(
    val exerciseKey: String,
    val recordMode: RecordMode,
    val sets: List<ArchivedSet>,
)

data class ArchivedSessionSection(
    val name: String?,
    val exercises: List<ArchivedSessionExercise>,
)

data class ArchivedSession(
    val key: String,
    val localDate: LocalDate,
    val completedAtUTC: Instant,
    val durationMinutes: Int,
    val trainingFocus: List<BodyPart>,
    val sections: List<ArchivedSessionSection>,
)

data class ArchivedSummary(
    val localDate: LocalDate,
    val sessionKey: String?,
    val text: String,
)

sealed interface ArchivedBodyMetricKind {
    data class BuiltIn(val metric: BuiltInBodyMetric) : ArchivedBodyMetricKind
    data object Custom : ArchivedBodyMetricKind
}

data class ArchivedBodyMetric(
    val key: String,
    val kind: ArchivedBodyMetricKind,
    val name: String?,
    val unit: String?,
)

data class ArchivedBodyMeasurement(
    val metricKey: String,
    val localDay: LocalDate,
    val value: DecimalValue,
    val enteredUnit: String,
)

data class ArchivedAttribution(
    val sourceName: String,
    val licenseName: String,
    val licenseText: String,
    val exerciseKeys: List<String>,
)

/** Validated, decoded FCPA snapshot held in memory or ArchiveSnapshotStore. */
data class ArchiveSnapshot(
    val frames: List<InteropFrame>,
    val manifest: ArchiveManifest,
    val student: ArchiveStudentInfo?,
    val exercises: List<ArchivedExercise> = emptyList(),
    val sessions: List<ArchivedSession> = emptyList(),
    val summaries: List<ArchivedSummary> = emptyList(),
    val bodyMetrics: List<ArchivedBodyMetric> = emptyList(),
    val bodyMeasurements: List<ArchivedBodyMeasurement> = emptyList(),
    val attribution: ArchivedAttribution? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ArchiveSnapshot) return false
        return manifest == other.manifest &&
            student == other.student &&
            frames.size == other.frames.size &&
            frames.zip(other.frames).all { (a, b) -> a.section == b.section && a.jsonUTF8.contentEquals(b.jsonUTF8) }
    }

    override fun hashCode(): Int {
        var result = manifest.hashCode()
        result = 31 * result + (student?.hashCode() ?: 0)
        frames.forEach { result = 31 * result + (31 * it.section + it.jsonUTF8.contentHashCode()) }
        return result
    }

    fun validateIntegrity() {
        val payload = FcpaCodec.plaintext(frames)
        try {
            FcpaCodec.decodePayload(payload, frames.size.toLong())
        } finally {
            payload.fill(0)
        }
    }

    companion object {
        fun fromFrames(frames: List<InteropFrame>): ArchiveSnapshot {
            val payload = FcpaCodec.plaintext(frames)
            val validated = try {
                FcpaCodec.decodePayload(payload, frames.size.toLong())
            } finally {
                payload.fill(0)
            }
            val manifestObj = validated.first().value(CanonicalJsonProfile.FCPA)
            val sourceID = CanonicalJsonWire.decodeFcpaUuid(manifestObj["sourceID"] ?: JsonNull)
            val studentArchiveID = CanonicalJsonWire.decodeFcpaUuid(manifestObj["studentArchiveID"] ?: JsonNull)
            val snapshotAtUTC = CanonicalJsonWire.decodeFcpaInstant(manifestObj["snapshotAtUTC"] ?: JsonNull)
            val modulesObj = manifestObj.requireObject("modules")
            val modules = ArchiveModule.entries.filterTo(linkedSetOf()) { module ->
                (modulesObj[module.name] as? JsonBool)?.value == true
            }
            val countsObj = manifestObj.requireObject("counts")
            val counts = ArchiveCounts(
                student = countsObj.requireInt("student"),
                exercise = countsObj.requireInt("exercise"),
                session = countsObj.requireInt("session"),
                summary = countsObj.requireInt("summary"),
                bodyMetric = countsObj.requireInt("bodyMetric"),
                bodyMeasurement = countsObj.requireInt("bodyMeasurement"),
                attribution = countsObj.requireInt("attribution"),
            )
            val studentFrame = validated.firstOrNull { it.section == 2 }?.value(CanonicalJsonProfile.FCPA)
            val student = studentFrame?.let {
                ArchiveStudentInfo(
                    displayName = it.optionalString("displayName"),
                    sex = it.optionalString("sex"),
                )
            }
            val exercises = validated.filter { it.section == 3 }.map { frame ->
                val obj = frame.value(CanonicalJsonProfile.FCPA)
                val infoName = obj.optionalString("name")
                val info = if (infoName != null) {
                    ArchivedExerciseInfo(
                        name = infoName,
                        primaryMuscles = obj.stringList("primaryMuscles"),
                        secondaryMuscles = obj.stringList("secondaryMuscles"),
                        equipment = obj.requireString("equipment"),
                    )
                } else null
                ArchivedExercise(
                    key = obj.requireString("key"),
                    placeholderNumber = obj.requireInt("placeholderNumber"),
                    kind = when (obj.requireString("kind")) {
                        "builtIn" -> ArchivedExerciseKind.builtIn
                        "custom" -> ArchivedExerciseKind.custom
                        else -> ArchivedExerciseKind.oneOff
                    },
                    isAssisted = (obj["isAssisted"] as JsonBool).value,
                    info = info,
                )
            }
            val sessions = validated.filter { it.section == 4 }.map { frame ->
                val obj = frame.value(CanonicalJsonProfile.FCPA)
                val sectionList = obj.requireArrayValue("sections").map { sectionVal ->
                    val sObj = sectionVal as JsonObject
                    val entryList = sObj.requireArrayValue("exercises").map { exVal ->
                        val eObj = exVal as JsonObject
                        val setList = eObj.requireArrayValue("sets").map { setVal ->
                            val setObj = setVal as JsonObject
                            ArchivedSet(
                                unit = MeasurementUnit.parse(setObj.requireString("unit")),
                                side = SetSide.parse(setObj.requireString("side")),
                                weightValue = setObj.optionalDecimal("weightValue"),
                                repetitionCount = setObj.optionalDecimal("repetitionCount"),
                                durationSeconds = setObj.optionalDecimal("durationSeconds"),
                                leftValue = setObj.optionalDecimal("leftValue"),
                                rightValue = setObj.optionalDecimal("rightValue"),
                                distanceValue = setObj.optionalDecimal("distanceValue"),
                                speedValue = setObj.optionalDecimal("speedValue"),
                                resistanceValue = setObj.optionalDecimal("resistanceValue"),
                            )
                        }
                        ArchivedSessionExercise(
                            exerciseKey = eObj.requireString("exerciseKey"),
                            recordMode = RecordMode.parse(eObj.requireString("recordMode")),
                            sets = setList,
                        )
                    }
                    ArchivedSessionSection(
                        name = sObj.optionalString("name"),
                        exercises = entryList,
                    )
                }
                ArchivedSession(
                    key = obj.requireString("key"),
                    localDate = CanonicalJsonWire.decodeFcpaLocalDate(obj["localDate"] ?: JsonNull),
                    completedAtUTC = CanonicalJsonWire.decodeFcpaInstant(obj["completedAtUTC"] ?: JsonNull),
                    durationMinutes = obj.requireInt("durationMinutes"),
                    trainingFocus = obj.stringList("trainingFocus").map(BodyPart::parse),
                    sections = sectionList,
                )
            }
            val summaries = validated.filter { it.section == 5 }.map { frame ->
                val obj = frame.value(CanonicalJsonProfile.FCPA)
                ArchivedSummary(
                    localDate = CanonicalJsonWire.decodeFcpaLocalDate(obj["localDate"] ?: JsonNull),
                    sessionKey = obj.optionalString("sessionKey"),
                    text = obj.requireString("text"),
                )
            }
            val bodyMetrics = validated.filter { it.section == 6 }.map { frame ->
                val obj = frame.value(CanonicalJsonProfile.FCPA)
                val rawKind = obj.requireString("kind")
                val kind = if (rawKind == "custom") {
                    ArchivedBodyMetricKind.Custom
                } else {
                    ArchivedBodyMetricKind.BuiltIn(BuiltInBodyMetric.entries.single { it.name == rawKind })
                }
                ArchivedBodyMetric(
                    key = obj.requireString("key"),
                    kind = kind,
                    name = obj.optionalString("name"),
                    unit = obj.optionalString("unit"),
                )
            }
            val bodyMeasurements = validated.filter { it.section == 7 }.map { frame ->
                val obj = frame.value(CanonicalJsonProfile.FCPA)
                ArchivedBodyMeasurement(
                    metricKey = obj.requireString("metricKey"),
                    localDay = CanonicalJsonWire.decodeFcpaLocalDate(obj["localDay"] ?: JsonNull),
                    value = CanonicalJsonWire.decodeDecimal(obj["value"] ?: JsonNull),
                    enteredUnit = obj.requireString("enteredUnit"),
                )
            }
            val attribution = validated.firstOrNull { it.section == 8 }?.value(CanonicalJsonProfile.FCPA)?.let { obj ->
                ArchivedAttribution(
                    sourceName = obj.requireString("sourceName"),
                    licenseName = obj.requireString("licenseName"),
                    licenseText = obj.requireString("licenseText"),
                    exerciseKeys = obj.stringList("exerciseKeys"),
                )
            }
            return ArchiveSnapshot(
                frames = validated,
                manifest = ArchiveManifest(
                    sourceID = sourceID,
                    studentArchiveID = studentArchiveID,
                    snapshotAtUTC = snapshotAtUTC,
                    modules = modules,
                    counts = counts,
                ),
                student = student,
                exercises = exercises,
                sessions = sessions,
                summaries = summaries,
                bodyMetrics = bodyMetrics,
                bodyMeasurements = bodyMeasurements,
                attribution = attribution,
            )
        }

        private fun JsonObject.requireString(key: String): String =
            (this[key] as? JsonString)?.value ?: throw IllegalArgumentException("Missing string $key")

        private fun JsonObject.stringList(key: String): List<String> =
            requireArrayValue(key).map { (it as JsonString).value }

        private fun JsonObject.optionalDecimal(key: String): DecimalValue? =
            this[key]?.takeIf { it != JsonNull }?.let(CanonicalJsonWire::decodeDecimal)

        fun shortSourceLabel(sourceID: UUID): String {
            val bytes = ByteBuffer.allocate(16)
                .putLong(sourceID.mostSignificantBits)
                .putLong(sourceID.leastSignificantBits)
                .array()
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val value = ((digest[0].toLong() and 0xFF) shl 24) or
                ((digest[1].toLong() and 0xFF) shl 16) or
                ((digest[2].toLong() and 0xFF) shl 8) or
                (digest[3].toLong() and 0xFF)
            return "%04d".format(value % 10_000L)
        }
    }
}

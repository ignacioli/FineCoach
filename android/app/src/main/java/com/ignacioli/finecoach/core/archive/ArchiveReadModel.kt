package com.ignacioli.finecoach.core.archive

import android.content.Context
import androidx.annotation.StringRes
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.ExerciseCatalogMetadata
import com.ignacioli.finecoach.core.application.LoadedExerciseCatalog
import com.ignacioli.finecoach.core.domain.body.BodyMetricUnitRuleKind
import com.ignacioli.finecoach.core.domain.body.BuiltInUnitConversion
import com.ignacioli.finecoach.core.domain.common.BodyPart
import com.ignacioli.finecoach.core.domain.common.ExerciseSourceKind
import com.ignacioli.finecoach.core.domain.common.MeasurementUnit
import com.ignacioli.finecoach.core.domain.common.NormalizedName
import com.ignacioli.finecoach.core.domain.common.RecordMode
import com.ignacioli.finecoach.core.domain.common.SessionExerciseID
import com.ignacioli.finecoach.core.domain.common.SessionID
import com.ignacioli.finecoach.core.domain.common.SetRecordingState
import com.ignacioli.finecoach.core.domain.common.StableExerciseID
import com.ignacioli.finecoach.core.domain.common.StudentID
import com.ignacioli.finecoach.core.domain.common.TrainingSetID
import com.ignacioli.finecoach.core.domain.common.isSimplifiedChineseLocale
import com.ignacioli.finecoach.core.domain.progress.Comparison
import com.ignacioli.finecoach.core.domain.training.CompletedSession
import com.ignacioli.finecoach.core.domain.training.DecimalValue
import com.ignacioli.finecoach.core.domain.training.SessionExercise
import com.ignacioli.finecoach.core.domain.training.SessionNotes
import com.ignacioli.finecoach.core.domain.training.SessionStatistics
import com.ignacioli.finecoach.core.domain.training.TrainingSet
import java.math.RoundingMode
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.text.Normalizer
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

enum class ArchiveModuleError { MODULE_NOT_INCLUDED }

class ArchiveModuleException(val error: ArchiveModuleError) : Exception(error.name)

enum class ViewerDateRangePreset(
    val days: Int,
    @StringRes val titleRes: Int,
) {
    LAST_7(7, R.string.viewer_date_preset_last_7),
    LAST_30(30, R.string.viewer_date_preset_last_30),
    LAST_90(90, R.string.viewer_date_preset_last_90);

    fun localizedTitle(context: Context): String = context.getString(titleRes)

    fun range(endingAt: LocalDate): ClosedRange<LocalDate> = endingAt.minusDays((days - 1).toLong())..endingAt
}

data class ArchiveSessionFilter(
    val dateRange: ClosedRange<LocalDate>? = null,
    val trainingFocus: Set<BodyPart> = emptySet(),
    val exerciseNameQuery: String? = null,
) {
    val normalizedQuery: String?
        get() = exerciseNameQuery?.trim()?.takeIf { it.isNotEmpty() }

    val isEmpty: Boolean
        get() = dateRange == null && trainingFocus.isEmpty() && normalizedQuery == null
}

data class ArchiveExerciseEntry(
    val key: String,
    val placeholderNumber: Int,
    val kind: ArchivedExerciseKind,
    val isAssisted: Boolean,
    val info: ArchivedExerciseInfo?,
)

data class ArchiveDisplayQuantity(
    val value: DecimalValue,
    val unit: String,
)

/** Pure display-only unit conversion for viewer local display settings (M2-FR-032). */
data class ArchiveDisplayConverter(
    val settings: ArchiveDisplaySettings,
) {
    fun weight(value: DecimalValue, storedUnit: MeasurementUnit): ArchiveDisplayQuantity = when (storedUnit) {
        MeasurementUnit.kilograms -> convertKilograms(value)
        MeasurementUnit.pounds -> convertPounds(value)
        MeasurementUnit.repetitions, MeasurementUnit.seconds, MeasurementUnit.none ->
            ArchiveDisplayQuantity(value, "")
    }

    fun measurement(measurement: ArchivedBodyMeasurement, metric: ArchivedBodyMetric): ArchiveDisplayQuantity {
        val builtIn = (metric.kind as? ArchivedBodyMetricKind.BuiltIn)?.metric
            ?: return ArchiveDisplayQuantity(measurement.value, measurement.enteredUnit)
        if (measurement.enteredUnit != builtIn.canonicalUnit) {
            return ArchiveDisplayQuantity(measurement.value, measurement.enteredUnit)
        }
        return when (builtIn.rule) {
            BodyMetricUnitRuleKind.weight -> convertKilograms(measurement.value)
            BodyMetricUnitRuleKind.length -> convertCentimeters(measurement.value)
            BodyMetricUnitRuleKind.percent, BodyMetricUnitRuleKind.customUnit ->
                ArchiveDisplayQuantity(measurement.value, measurement.enteredUnit)
        }
    }

    private fun convertKilograms(value: DecimalValue): ArchiveDisplayQuantity = when (settings.weightUnit) {
        "lb" -> ArchiveDisplayQuantity(BuiltInUnitConversion.weight(value, "lb"), "lb")
        else -> ArchiveDisplayQuantity(value, "kg")
    }

    private fun convertPounds(value: DecimalValue): ArchiveDisplayQuantity = when (settings.weightUnit) {
        "lb" -> ArchiveDisplayQuantity(value, "lb")
        else -> {
            val kg = BuiltInUnitConversion.canonicalKilograms(value, "lb")
            val rounded = DecimalValue.fromBigDecimal(kg.decimal.setScale(2, RoundingMode.HALF_UP))
            ArchiveDisplayQuantity(rounded, "kg")
        }
    }

    private fun convertCentimeters(value: DecimalValue): ArchiveDisplayQuantity = when (settings.lengthUnit) {
        "in" -> ArchiveDisplayQuantity(BuiltInUnitConversion.length(value, "in"), "in")
        else -> ArchiveDisplayQuantity(value, "cm")
    }
}

/** Read-only viewer store port: loads snapshot, manages local display-settings.json, and deletes local archive. */
interface ArchiveReadStore {
    fun loadSnapshot(): ArchiveSnapshot?
    fun readDisplaySettings(): ArchiveDisplaySettings
    fun writeDisplaySettings(settings: ArchiveDisplaySettings)
    fun deleteAll()
}

class ArchiveSnapshotStoreReadAdapter(
    private val store: ArchiveSnapshotStore,
) : ArchiveReadStore {
    override fun loadSnapshot(): ArchiveSnapshot? = store.load()
    override fun readDisplaySettings(): ArchiveDisplaySettings = store.readDisplaySettings()
    override fun writeDisplaySettings(settings: ArchiveDisplaySettings) = store.writeDisplaySettings(settings)
    override fun deleteAll() = store.deleteAll()
}

/**
 * Pure read-only queries and comparison adapter over an already loaded ArchiveSnapshot.
 * Holds zero Coach repositories, DAOs, or write use cases.
 */
class ArchiveReadContent(
    val snapshot: ArchiveSnapshot,
    private val catalogMetadata: Map<StableExerciseID, ExerciseCatalogMetadata> = emptyMap(),
) {
    constructor(snapshot: ArchiveSnapshot, catalog: LoadedExerciseCatalog) : this(snapshot, catalog.metadata)

    private val exercisesByKey = snapshot.exercises.associateBy { it.key }
    private val sessionsByKey = snapshot.sessions.associateBy { it.key }
    private val sessionKeysById = snapshot.sessions.associate { sessionId(it.key) to it.key }

    val manifest: ArchiveManifest get() = snapshot.manifest
    val sourceLabel: String get() = ArchiveSnapshot.shortSourceLabel(manifest.sourceID)
    val studentDisplayName: String? get() = snapshot.student?.displayName
    val studentSex: String? get() = snapshot.student?.sex

    val hasTrainingRecords: Boolean get() = ArchiveModule.trainingRecords in manifest.modules
    val hasBodyData: Boolean get() = ArchiveModule.bodyData in manifest.modules
    val hasSummaries: Boolean get() = ArchiveModule.summaries in manifest.modules
    val hasExerciseInfo: Boolean get() = ArchiveModule.exerciseInfo in manifest.modules
    val isTrendsAvailable: Boolean get() = ArchiveModule.trends in manifest.modules && hasTrainingRecords
    val isNameSearchAvailable: Boolean get() = hasExerciseInfo && hasTrainingRecords

    fun referenceDay(zone: ZoneId): LocalDate = manifest.snapshotAtUTC.atZone(zone).toLocalDate()

    fun sessions(
        filter: ArchiveSessionFilter = ArchiveSessionFilter(),
        catalogMetadata: Map<StableExerciseID, ExerciseCatalogMetadata> = this.catalogMetadata,
    ): List<ArchivedSession> {
        if (!hasTrainingRecords) throw ArchiveModuleException(ArchiveModuleError.MODULE_NOT_INCLUDED)
        val query = filter.normalizedQuery
        if (query != null && !isNameSearchAvailable) {
            throw ArchiveModuleException(ArchiveModuleError.MODULE_NOT_INCLUDED)
        }
        val matchingKeys = query?.let { needle ->
            snapshot.exercises.mapNotNull { ex ->
                if (matchesExerciseQuery(ex, needle, catalogMetadata)) ex.key else null
            }.toSet()
        }
        return snapshot.sessions.filter { session ->
            val inRange = filter.dateRange == null || session.localDate in filter.dateRange
            val matchesFocus = filter.trainingFocus.isEmpty() || session.trainingFocus.any { it in filter.trainingFocus }
            val matchesName = matchingKeys == null ||
                session.sections.asSequence().flatMap { it.exercises.asSequence() }.any { it.exerciseKey in matchingKeys }
            inRange && matchesFocus && matchesName
        }.sortedWith(compareByDescending<ArchivedSession> { it.completedAtUTC }.thenBy { it.key })
    }

    fun session(key: String): ArchivedSession? = sessionsByKey[key]
    fun exercise(key: String): ArchivedExercise? = exercisesByKey[key]

    fun summaries(forSessionKey: String?): List<ArchivedSummary> {
        if (!hasSummaries) throw ArchiveModuleException(ArchiveModuleError.MODULE_NOT_INCLUDED)
        return snapshot.summaries.filter { it.sessionKey == forSessionKey }
    }

    fun exercises(
        nameQuery: String? = null,
        catalogMetadata: Map<StableExerciseID, ExerciseCatalogMetadata> = this.catalogMetadata,
    ): List<ArchiveExerciseEntry> {
        if (!hasTrainingRecords) throw ArchiveModuleException(ArchiveModuleError.MODULE_NOT_INCLUDED)
        val query = ArchiveSessionFilter(exerciseNameQuery = nameQuery).normalizedQuery
        if (query != null && !isNameSearchAvailable) {
            throw ArchiveModuleException(ArchiveModuleError.MODULE_NOT_INCLUDED)
        }
        val used = snapshot.sessions.asSequence()
            .flatMap { it.sections.asSequence() }
            .flatMap { it.exercises.asSequence() }
            .map { it.exerciseKey }
            .toSet()
        return snapshot.exercises
            .asSequence()
            .filter { it.key in used }
            .filter { query == null || matchesExerciseQuery(it, query, catalogMetadata) }
            .sortedBy { it.placeholderNumber }
            .map { ArchiveExerciseEntry(it.key, it.placeholderNumber, it.kind, it.isAssisted, it.info) }
            .toList()
    }

    fun trendExercises(): List<ArchiveExerciseEntry> {
        if (!isTrendsAvailable) throw ArchiveModuleException(ArchiveModuleError.MODULE_NOT_INCLUDED)
        return exercises()
    }

    fun recordModes(forExerciseKey: String): List<RecordMode> {
        val used = snapshot.sessions.asSequence()
            .flatMap { it.sections.asSequence() }
            .flatMap { it.exercises.asSequence() }
            .filter { it.exerciseKey == forExerciseKey }
            .map { it.recordMode }
            .toSet()
        return RecordMode.entries.filter { it in used }
    }

    fun loadDirection(forExerciseKey: String): Comparison.LoadDirection =
        if (exercisesByKey[forExerciseKey]?.isAssisted == true) Comparison.LoadDirection.decreaseIsImprovement
        else Comparison.LoadDirection.increaseIsImprovement

    fun trend(forExerciseKey: String, recordMode: RecordMode): List<Comparison.SetTrendPoint> {
        if (!isTrendsAvailable) throw ArchiveModuleException(ArchiveModuleError.MODULE_NOT_INCLUDED)
        return Comparison.exerciseTrend(
            exerciseID = exerciseId(forExerciseKey),
            recordMode = recordMode,
            sessions = completedSessions(setOf(forExerciseKey)),
            loadDirection = loadDirection(forExerciseKey),
        )
    }

    fun personalRecords(forExerciseKey: String, recordMode: RecordMode): Comparison.PersonalRecordSet {
        if (!isTrendsAvailable) throw ArchiveModuleException(ArchiveModuleError.MODULE_NOT_INCLUDED)
        return Comparison.personalRecords(
            exerciseID = exerciseId(forExerciseKey),
            recordMode = recordMode,
            sessions = completedSessions(setOf(forExerciseKey)),
            loadDirection = loadDirection(forExerciseKey),
        )
    }

    fun sessionKey(forId: SessionID): String? = sessionKeysById[forId]

    fun bodyMetrics(): List<ArchivedBodyMetric> {
        if (!hasBodyData) throw ArchiveModuleException(ArchiveModuleError.MODULE_NOT_INCLUDED)
        return snapshot.bodyMetrics
    }

    fun measurements(forMetricKey: String): List<ArchivedBodyMeasurement> {
        if (!hasBodyData) throw ArchiveModuleException(ArchiveModuleError.MODULE_NOT_INCLUDED)
        return snapshot.bodyMeasurements
            .filter { it.metricKey == forMetricKey }
            .sortedBy { it.localDay }
    }

    private fun completedSessions(exerciseKeys: Set<String>): List<CompletedSession> =
        snapshot.sessions.mapNotNull { session -> mapCompletedSession(session, exerciseKeys) }

    private fun mapCompletedSession(session: ArchivedSession, exerciseKeys: Set<String>): CompletedSession? {
        val sid = sessionId(session.key)
        val mapped = mutableListOf<SessionExercise>()
        var order = 0u
        session.sections.forEachIndexed { sectionIndex, section ->
            section.exercises.forEachIndexed { entryIndex, entry ->
                val currentOrder = order
                order += 1u
                if (entry.exerciseKey !in exerciseKeys) return@forEachIndexed
                val eid = SessionExerciseID.fromUUID(derivedUuid("entry/${session.key}/$sectionIndex/$entryIndex"))
                val sets = entry.sets.mapIndexed { setIndex, set ->
                    TrainingSet(
                        trainingSetID = TrainingSetID.fromUUID(derivedUuid("set/${session.key}/$sectionIndex/$entryIndex/$setIndex")),
                        sessionExerciseID = eid,
                        orderIndex = setIndex.toUInt(),
                        state = SetRecordingState.completed,
                        recordMode = entry.recordMode,
                        weightValue = set.weightValue,
                        repetitionCount = set.repetitionCount,
                        durationSeconds = set.durationSeconds,
                        unit = set.unit,
                        side = set.side,
                        leftValue = set.leftValue,
                        rightValue = set.rightValue,
                        distanceValue = set.distanceValue,
                        speedValue = set.speedValue,
                        resistanceValue = set.resistanceValue,
                        createdAtUTC = session.completedAtUTC,
                        updatedAtUTC = session.completedAtUTC,
                        completedAtUTC = session.completedAtUTC,
                    )
                }
                mapped += SessionExercise(
                    eid,
                    sid,
                    currentOrder,
                    ExerciseSourceKind.custom,
                    exerciseId(entry.exerciseKey),
                    NormalizedName.parse(entry.exerciseKey),
                    entry.recordMode,
                    null,
                    null,
                    sets,
                )
            }
        }
        val duration = DecimalValue.parse((maxOf(0, session.durationMinutes) * 60).toString())
        return CompletedSession(
            sessionID = sid,
            studentID = StudentID.fromUUID(derivedUuid("student")),
            studentDisplayName = NormalizedName.parse("archive"),
            startedAtUTC = session.completedAtUTC.minusSeconds(session.durationMinutes.toLong() * 60L),
            completedAtUTC = session.completedAtUTC,
            trainingFocus = session.trainingFocus.toSet(),
            notes = SessionNotes(null, null, emptyMap()),
            exercises = mapped,
            statistics = SessionStatistics(
                completedSetCount = mapped.sumOf { it.sets.size },
                displayedDurationSeconds = duration,
                ordinaryTrainingVolume = null,
            ),
            revision = 0uL,
        )
    }

    companion object {
        fun exerciseId(key: String): StableExerciseID = StableExerciseID.parse("archive.exercise.$key")
        fun sessionId(key: String): SessionID = SessionID.fromUUID(derivedUuid("session/$key"))

        private fun normalizeExerciseKey(raw: String): String =
            Normalizer.normalize(raw.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)

        fun findCatalogMetadata(
            rawName: String,
            catalogMetadata: Map<StableExerciseID, ExerciseCatalogMetadata>,
        ): ExerciseCatalogMetadata? {
            if (catalogMetadata.isEmpty()) return null
            val target = normalizeExerciseKey(rawName)
            if (target.isEmpty()) return null
            return catalogMetadata.values.firstOrNull { meta ->
                normalizeExerciseKey(meta.canonicalName) == target ||
                    (meta.englishName.isNotBlank() && normalizeExerciseKey(meta.englishName) == target)
            }
        }

        fun resolveBuiltInExerciseName(
            rawName: String,
            catalogMetadata: Map<StableExerciseID, ExerciseCatalogMetadata>,
            locale: Locale = Locale.getDefault(),
        ): String {
            val matched = findCatalogMetadata(rawName, catalogMetadata) ?: return rawName
            return if (isSimplifiedChineseLocale(locale) || matched.englishName.isBlank()) {
                matched.canonicalName.ifBlank { rawName }
            } else {
                matched.englishName
            }
        }

        private fun matchesExerciseQuery(
            exercise: ArchivedExercise,
            needle: String,
            catalogMetadata: Map<StableExerciseID, ExerciseCatalogMetadata>,
        ): Boolean {
            val info = exercise.info ?: return false
            if (info.name.contains(needle, ignoreCase = true)) return true
            if (exercise.kind != ArchivedExerciseKind.builtIn) return false
            val matched = findCatalogMetadata(info.name, catalogMetadata) ?: return false
            return matched.canonicalName.contains(needle, ignoreCase = true) ||
                (matched.englishName.isNotBlank() && matched.englishName.contains(needle, ignoreCase = true))
        }

        private fun derivedUuid(seed: String): UUID {
            val digest = MessageDigest.getInstance("SHA-256").digest("fcpa.v1/$seed".toByteArray(Charsets.UTF_8))
            val buf = ByteBuffer.wrap(digest, 0, 16)
            return UUID(buf.getLong(), buf.getLong())
        }
    }
}

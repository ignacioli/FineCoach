package com.ignacioli.finecoach.core.reporting

import com.ignacioli.finecoach.core.application.ExerciseCatalogMetadata
import com.ignacioli.finecoach.core.application.ExercisePreferenceRecord
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.training.CompletedSession
import com.ignacioli.finecoach.core.domain.progress.SessionGains
import com.ignacioli.finecoach.core.presentation.ExerciseDisplayNameResolver
import java.util.Locale

/** Each new flow starts with the iOS privacySafeDefaults; opt-ins are never persisted. */
data class ShareReportSelection(val trainingRecord: Boolean = true, val exercisesAndSets: Boolean = true,
    val summary: Boolean = true, val personalBests: Boolean = false, val trainingVolume: Boolean = false,
    val gains: Boolean = false)

object ShareReportPolicy {
    fun part(label: String?): BodyPart? = BodyPart.fromLabel(label)
    fun names(parts: Set<BodyPart>, locale: Locale = Locale.getDefault()): String {
        val separator = if (isSimplifiedChineseLocale(locale)) "、" else ", "
        return BodyPart.entries.filter { it in parts }.joinToString(separator) { it.displayName(locale) }
    }
    fun makeDTO(completed: CompletedSession, selection: ShareReportSelection = ShareReportSelection(),
        gains: SessionGains = SessionGains(), catalog: Map<StableExerciseID, ExerciseCatalogMetadata> = emptyMap(),
        locale: Locale = Locale.getDefault(),
        preferences: Map<StableExerciseID, ExercisePreferenceRecord> = emptyMap()): ShareReportDTO {
        val exercises = if (selection.exercisesAndSets) completed.exercises.sortedBy { it.orderIndex }.map { exercise ->
            val facet = exercise.sourceID?.takeIf { exercise.sourceKind == ExerciseSourceKind.builtIn }?.let { catalog[it] }
            val resolvedName = ExerciseDisplayNameResolver.resolve(
                exercise.sourceKind, exercise.sourceID, exercise.displayNameSnapshot.value,
                catalog, preferences, locale,
            )
            ShareReportExerciseDTO(resolvedName,
                exercise.sets.filter { it.contributesToStatistics }.sortedBy { it.orderIndex }.map {
                    ShareReportSetDTO(it.orderIndex.toInt(), it.displaySummary(locale = locale), it.repetitionCount?.canonicalString)
                }, facet?.equipmentClass, part(facet?.primaryMuscleGroup), facet?.secondaryMuscleGroups.orEmpty().mapNotNull(::part).toSet())
        } else emptyList()
        return ShareReportDTO(studentDisplayName = completed.studentDisplayName.value.takeIf { selection.trainingRecord },
            sessionDateUTC = completed.completedAtUTC.takeIf { selection.trainingRecord },
            durationSeconds = completed.statistics.displayedDurationSeconds.canonicalString.takeIf { selection.trainingRecord },
            trainingFocus = names(completed.trainingFocus, locale).takeIf { selection.trainingRecord },
            studentFacingSummary = completed.notes.studentFacingSummary?.value?.trim()?.takeIf { selection.summary && it.isNotEmpty() },
            trainingVolume = completed.statistics.ordinaryTrainingVolume?.canonicalString?.takeIf { selection.trainingVolume }, exercises = exercises,
            personalBests = if (selection.personalBests) gains.records.map {
                ShareReportBestDTO(
                    ExerciseDisplayNameResolver.resolve(null, it.exerciseID, it.displayName, catalog, preferences, locale),
                    it.kind.name, it.set.displaySummary(locale = locale),
                )
            } else emptyList(),
            gainRows = if (selection.gains) gains.rows.map {
                ShareReportGainDTO(
                    ExerciseDisplayNameResolver.resolve(null, it.exerciseID, it.displayName, catalog, preferences, locale),
                    it.isNewRecord, it.previous.displaySummary(locale = locale), it.current.displaySummary(locale = locale),
                )
            } else emptyList(),
            milestoneSessionNumber = gains.milestoneSessionNumber.takeIf { selection.gains },
            attendanceStreakWeeks = gains.attendanceStreakWeeks.takeIf { selection.gains })
    }
}

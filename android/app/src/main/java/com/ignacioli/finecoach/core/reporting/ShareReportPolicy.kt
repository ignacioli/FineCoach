package com.ignacioli.finecoach.core.reporting

import com.ignacioli.finecoach.core.application.ExerciseCatalogMetadata
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.training.CompletedSession
import com.ignacioli.finecoach.core.domain.progress.SessionGains

/** Each new flow starts with the iOS privacySafeDefaults; opt-ins are never persisted. */
data class ShareReportSelection(val trainingRecord: Boolean = true, val exercisesAndSets: Boolean = true,
    val summary: Boolean = true, val personalBests: Boolean = false, val trainingVolume: Boolean = false,
    val gains: Boolean = false)

object ShareReportPolicy {
    private val labels = listOf("胸", "肩", "背", "大腿", "小腿", "臂", "臀", "核心")
    fun part(label: String?): BodyPart? = labels.indexOf(label).takeIf { it >= 0 }?.let { BodyPart.entries[it] }
    fun names(parts: Set<BodyPart>) = BodyPart.entries.filter { it in parts }.joinToString("、") { labels[it.ordinal] }
    fun makeDTO(completed: CompletedSession, selection: ShareReportSelection = ShareReportSelection(),
        gains: SessionGains = SessionGains(), catalog: Map<StableExerciseID, ExerciseCatalogMetadata> = emptyMap()): ShareReportDTO {
        val exercises = if (selection.exercisesAndSets) completed.exercises.sortedBy { it.orderIndex }.map { exercise ->
            val facet = exercise.sourceID?.takeIf { exercise.sourceKind == ExerciseSourceKind.builtIn }?.let { catalog[it] }
            ShareReportExerciseDTO(exercise.displayNameSnapshot.value,
                exercise.sets.filter { it.contributesToStatistics }.sortedBy { it.orderIndex }.map {
                    ShareReportSetDTO(it.orderIndex.toInt(), it.displaySummary(), it.repetitionCount?.canonicalString)
                }, facet?.equipmentClass, part(facet?.primaryMuscleGroup), facet?.secondaryMuscleGroups.orEmpty().mapNotNull(::part).toSet())
        } else emptyList()
        return ShareReportDTO(studentDisplayName = completed.studentDisplayName.value.takeIf { selection.trainingRecord },
            sessionDateUTC = completed.completedAtUTC.takeIf { selection.trainingRecord },
            durationSeconds = completed.statistics.displayedDurationSeconds.canonicalString.takeIf { selection.trainingRecord },
            trainingFocus = names(completed.trainingFocus).takeIf { selection.trainingRecord },
            studentFacingSummary = completed.notes.studentFacingSummary?.value?.trim()?.takeIf { selection.summary && it.isNotEmpty() },
            trainingVolume = completed.statistics.ordinaryTrainingVolume?.canonicalString?.takeIf { selection.trainingVolume }, exercises = exercises,
            personalBests = if (selection.personalBests) gains.records.map { ShareReportBestDTO(it.displayName, it.kind.name, it.set.displaySummary()) } else emptyList(),
            gainRows = if (selection.gains) gains.rows.map { ShareReportGainDTO(it.displayName, it.isNewRecord, it.previous.displaySummary(), it.current.displaySummary()) } else emptyList(),
            milestoneSessionNumber = gains.milestoneSessionNumber.takeIf { selection.gains },
            attendanceStreakWeeks = gains.attendanceStreakWeeks.takeIf { selection.gains })
    }
    fun gainsHint(gains: SessionGains): String? = buildList {
        if (gains.records.isNotEmpty()) add("${gains.records.size} 项新纪录")
        gains.milestoneSessionNumber?.let { add("第 $it 节课") }
        gains.attendanceStreakWeeks?.let { add("连续 $it 周") }
        if (gains.progress.isNotEmpty()) add("${gains.progress.size} 项进步")
    }.take(2).joinToString(" · ").ifEmpty { null }
}

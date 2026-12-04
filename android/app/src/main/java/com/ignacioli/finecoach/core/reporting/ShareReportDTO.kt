package com.ignacioli.finecoach.core.reporting

import com.ignacioli.finecoach.core.domain.common.BodyPart
import java.time.Instant

/** Export boundary: only allowlisted presentation values, never a storage/domain entity. */
data class ShareReportDTO(
    val schemaVersion: Int = 5,
    val studentDisplayName: String?,
    val sessionDateUTC: Instant?,
    val durationSeconds: String?,
    val trainingFocus: String?,
    val studentFacingSummary: String?,
    val trainingVolume: String?,
    val exercises: List<ShareReportExerciseDTO>,
    val personalBests: List<ShareReportBestDTO> = emptyList(),
    val gainRows: List<ShareReportGainDTO> = emptyList(),
    val milestoneSessionNumber: Int? = null,
    val attendanceStreakWeeks: Int? = null,
)
data class ShareReportSetDTO(val orderIndex: Int, val summary: String, val repetitionCount: String?)
data class ShareReportExerciseDTO(val displayName: String, val confirmedSets: List<ShareReportSetDTO>,
    val equipmentIcon: String?, val primaryBodyPart: BodyPart?, val secondaryBodyParts: Set<BodyPart>)
data class ShareReportBestDTO(val displayName: String, val kind: String, val summary: String)
data class ShareReportGainDTO(val displayName: String, val isNewRecord: Boolean, val previous: String, val current: String)

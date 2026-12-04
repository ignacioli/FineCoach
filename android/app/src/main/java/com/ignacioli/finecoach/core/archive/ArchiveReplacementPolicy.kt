package com.ignacioli.finecoach.core.archive

enum class ArchiveReplacementDecision {
    ACCEPT,
    DIFFERENT_SOURCE,
    DIFFERENT_STUDENT,
    NOT_NEWER,
}

/** Pure replacement eligibility check per fcpa-v1 §7; evaluation order is part of the contract. */
object ArchiveReplacementPolicy {
    fun evaluate(current: ArchiveManifest, candidate: ArchiveManifest): ArchiveReplacementDecision {
        if (candidate.sourceID != current.sourceID) return ArchiveReplacementDecision.DIFFERENT_SOURCE
        if (candidate.studentArchiveID != current.studentArchiveID) return ArchiveReplacementDecision.DIFFERENT_STUDENT
        if (!candidate.snapshotAtUTC.isAfter(current.snapshotAtUTC)) return ArchiveReplacementDecision.NOT_NEWER
        return ArchiveReplacementDecision.ACCEPT
    }
}

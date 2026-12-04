package com.ignacioli.finecoach.core.archive

import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.interop.fcbk.InteropFrame
import com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec
import com.ignacioli.finecoach.core.interop.fcpa.FcpaError
import com.ignacioli.finecoach.core.interop.fcpa.FcpaException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.time.Instant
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

/** Validated, decoded FCPA snapshot held in memory or ArchiveSnapshotStore. */
data class ArchiveSnapshot(
    val frames: List<InteropFrame>,
    val manifest: ArchiveManifest,
    val student: ArchiveStudentInfo?,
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
            )
        }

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

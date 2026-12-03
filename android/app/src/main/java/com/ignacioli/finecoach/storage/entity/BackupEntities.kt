package com.ignacioli.finecoach.storage.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// FCBK section 8, including archive.sourceID and archive.studentID.<UUID>.
@Entity(tableName = "backup_settings")
data class BackupSettingEntity(
    @PrimaryKey val key: String,
    val typedValue: String,
    val schemaVersion: Long,
) { override fun toString() = "BackupSettingEntity(redacted)" }

@Entity(tableName = "session_reports", indices = [Index("sessionID")], foreignKeys = [
    ForeignKey(entity = SessionEntity::class, parentColumns = ["id"], childColumns = ["sessionID"], onDelete = ForeignKey.CASCADE),
])
data class SessionReportEntity(
    @PrimaryKey val id: String,
    val sessionID: String,
    val generatedForRevision: String,
    val freshness: String,
    val createdAtUTC: String,
    val modules: String?,
    val handedToSystemAtUTC: String?,
) { override fun toString() = "SessionReportEntity(redacted)" }

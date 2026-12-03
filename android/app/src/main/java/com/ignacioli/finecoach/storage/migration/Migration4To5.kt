package com.ignacioli.finecoach.storage.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `backup_settings` (`key` TEXT NOT NULL, `typedValue` TEXT NOT NULL, `schemaVersion` INTEGER NOT NULL, PRIMARY KEY(`key`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `session_reports` (`id` TEXT NOT NULL, `sessionID` TEXT NOT NULL, `generatedForRevision` TEXT NOT NULL, `freshness` TEXT NOT NULL, `createdAtUTC` TEXT NOT NULL, `modules` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`sessionID`) REFERENCES `sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_session_reports_sessionID` ON `session_reports` (`sessionID`)")
        db.execSQL("ALTER TABLE session_reports ADD COLUMN handedToSystemAtUTC TEXT")
        // Preserve legacy metadata too: older callers still use its archive keys.
        db.execSQL("INSERT INTO backup_settings SELECT `key`, value, 1 FROM store_metadata WHERE `key` = 'archive.sourceID' OR `key` LIKE 'archive.studentID.%'")
    }
}

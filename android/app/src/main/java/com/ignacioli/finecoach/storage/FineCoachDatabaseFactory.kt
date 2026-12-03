package com.ignacioli.finecoach.storage

import android.content.Context
import com.ignacioli.finecoach.storage.migration.MIGRATION_3_4
import com.ignacioli.finecoach.storage.migration.MIGRATION_4_5
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ignacioli.finecoach.storage.migration.MIGRATION_1_2
import com.ignacioli.finecoach.storage.migration.MIGRATION_2_3
import com.ignacioli.finecoach.storage.migration.installAppointmentIntegrity
import com.ignacioli.finecoach.storage.value.StorageValueConverters
import java.time.Instant
import java.util.UUID

object FineCoachDatabaseFactory {
    const val DATABASE_NAME = "finecoach.db"
    const val CREATED_AT_KEY = "created_at"
    const val GENERATION_KEY = "store_generation"

    internal fun initializeGeneration(db: SupportSQLiteDatabase) {
        db.execSQL(
            "INSERT OR IGNORE INTO store_metadata (`key`, value) VALUES (?, ?)",
            arrayOf(GENERATION_KEY, UUID.randomUUID().toString()),
        )
    }

    // Blocking DAO operations must be called off the main thread. The caller
    // owns the database lifetime; no automatic open occurs in the app shell.
    fun create(context: Context): FineCoachDatabase {
        synchronized(com.ignacioli.finecoach.storage.backup.GenerationFiles.lock) {
            require(!context.isDeviceProtectedStorage) { "Credential-protected storage required" }
            require(!context.applicationContext.isDeviceProtectedStorage) { "Credential-protected storage required" }
            com.ignacioli.finecoach.storage.backup.RestoreGenerationSwitcher.recover(context)
            val name = com.ignacioli.finecoach.storage.backup.GenerationFiles.currentName(context)
            check(name == DATABASE_NAME || context.getDatabasePath(name).isFile) { "Current generation missing" }
            return openNamed(context, name)
        }
    }

    internal fun openNamed(context: Context, name: String): FineCoachDatabase {
        require(!context.isDeviceProtectedStorage) { "Credential-protected storage required" }
        require(com.ignacioli.finecoach.storage.backup.GenerationFiles.validName(name)) { "Invalid generation name" }
        val application = context.applicationContext
        require(!application.isDeviceProtectedStorage) { "Credential-protected storage required" }
        val path = application.getDatabasePath(name)
        return Room.databaseBuilder(application, FineCoachDatabase::class.java, path.absolutePath)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .addCallback(object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    installAppointmentIntegrity(db)
                    db.execSQL(
                        "INSERT INTO store_metadata (`key`, value) VALUES (?, ?)",
                        arrayOf(CREATED_AT_KEY, StorageValueConverters().instantToString(Instant.now())),
                    )
                    initializeGeneration(db)
                }
            })
            .build()
    }
}

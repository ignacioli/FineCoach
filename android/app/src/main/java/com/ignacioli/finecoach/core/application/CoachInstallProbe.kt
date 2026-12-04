package com.ignacioli.finecoach.core.application

import com.ignacioli.finecoach.storage.FineCoachDatabase
import java.util.concurrent.Callable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CoachInstallSnapshot(
    val onboardingCompleted: Boolean,
    val hasWorkData: Boolean,
)

interface CoachInstallProbe {
    suspend fun read(): CoachInstallSnapshot
}

/**
 * Read-only Room implementation: one transaction of bounded existence queries.
 * Work-data tables match iOS CoreDataCoachInstallProbe: students (including archived),
 * custom exercises, sessions (any state), templates, appointments, recurrence series,
 * course packages, credit adjustments, body measurements, and custom body metrics.
 * Built-in catalog rows, built-in metrics, store_metadata, and non-onboarding backup_settings keys (e.g. archive.*) do not count.
 */
class RoomCoachInstallProbe(private val database: FineCoachDatabase) : CoachInstallProbe {
    override suspend fun read(): CoachInstallSnapshot = withContext(Dispatchers.IO) {
        database.runInTransaction(Callable {
            val sql = database.openHelper.readableDatabase
            val onboarding = sql.query(
                "SELECT typedValue FROM backup_settings WHERE `key` = ? LIMIT 1",
                arrayOf(ONBOARDING_COMPLETED_KEY),
            ).use { cursor ->
                cursor.moveToFirst() && cursor.getString(0) == "true"
            }
            val hasWork = WORK_DATA_QUERIES.any { query ->
                sql.query(query).use { it.moveToFirst() }
            }
            CoachInstallSnapshot(onboardingCompleted = onboarding, hasWorkData = hasWork)
        })
    }

    companion object {
        const val ONBOARDING_COMPLETED_KEY = "onboarding.completed"

        private val WORK_DATA_QUERIES = listOf(
            "SELECT 1 FROM students LIMIT 1",
            "SELECT 1 FROM exercise_catalog WHERE kind = 'custom' LIMIT 1",
            "SELECT 1 FROM sessions LIMIT 1",
            "SELECT 1 FROM training_templates LIMIT 1",
            "SELECT 1 FROM appointments LIMIT 1",
            "SELECT 1 FROM recurrence_series LIMIT 1",
            "SELECT 1 FROM course_packages LIMIT 1",
            "SELECT 1 FROM credit_adjustments LIMIT 1",
            "SELECT 1 FROM body_measurements LIMIT 1",
            "SELECT 1 FROM body_metric_definitions WHERE kind = 'custom' LIMIT 1",
        )

        fun markOnboardingCompleted(database: FineCoachDatabase) {
            database.runInTransaction {
                val sql = database.openHelper.writableDatabase
                val exists = sql.query(
                    "SELECT 1 FROM backup_settings WHERE `key` = ? LIMIT 1",
                    arrayOf(ONBOARDING_COMPLETED_KEY),
                ).use { it.moveToFirst() }
                if (exists) {
                    sql.execSQL(
                        "UPDATE backup_settings SET typedValue = 'true', schemaVersion = 1 WHERE `key` = ?",
                        arrayOf(ONBOARDING_COMPLETED_KEY),
                    )
                } else {
                    sql.execSQL(
                        "INSERT INTO backup_settings (`key`, typedValue, schemaVersion) VALUES (?, 'true', 1)",
                        arrayOf(ONBOARDING_COMPLETED_KEY),
                    )
                }
            }
        }
    }
}

package com.ignacioli.finecoach.features.archiveimport

import android.content.Context
import androidx.annotation.StringRes
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.archive.ArchiveImportFailure
import com.ignacioli.finecoach.core.archive.ArchiveModule
import com.ignacioli.finecoach.core.archive.ArchiveReplaceFailure
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

object ArchiveImportPresentation {
    private val fileDatePattern = Regex("""-(\d{4})(\d{2})(\d{2})-\d{4}""")

    @StringRes
    fun failureMessageRes(failure: ArchiveImportFailure): Int = when (failure) {
        ArchiveImportFailure.WRONG_PASSWORD_OR_CORRUPTED -> R.string.archive_import_error_wrong_password
        ArchiveImportFailure.INCOMPATIBLE_VERSION -> R.string.archive_import_error_incompatible_version
        ArchiveImportFailure.INVALID_ARCHIVE,
        ArchiveImportFailure.INSTALL_STATE_UNAVAILABLE,
        ArchiveImportFailure.ALREADY_INSTALLED,
        ArchiveImportFailure.BLOCKED_BY_COACH_DATA,
        ArchiveImportFailure.INTERRUPTED,
        ArchiveImportFailure.IMPORT_IN_PROGRESS -> R.string.archive_import_error_invalid
    }

    fun failureMessage(failure: ArchiveImportFailure, context: Context? = null): String =
        context?.getString(failureMessageRes(failure)) ?: when (failure) {
            ArchiveImportFailure.WRONG_PASSWORD_OR_CORRUPTED -> "Incorrect password or corrupted file. No archive was created."
            ArchiveImportFailure.INCOMPATIBLE_VERSION -> "This archive is from an incompatible version of FineCoach. No archive was created."
            ArchiveImportFailure.INVALID_ARCHIVE,
            ArchiveImportFailure.INSTALL_STATE_UNAVAILABLE,
            ArchiveImportFailure.ALREADY_INSTALLED,
            ArchiveImportFailure.BLOCKED_BY_COACH_DATA,
            ArchiveImportFailure.INTERRUPTED,
            ArchiveImportFailure.IMPORT_IN_PROGRESS -> "Not a valid training archive. No archive was created."
        }

    @StringRes
    fun replaceFailureMessageRes(failure: ArchiveReplaceFailure): Int = when (failure) {
        ArchiveReplaceFailure.NOT_NEWER -> R.string.archive_replace_error_not_newer
        ArchiveReplaceFailure.DIFFERENT_SOURCE -> R.string.archive_replace_error_different_source
        ArchiveReplaceFailure.DIFFERENT_STUDENT -> R.string.archive_replace_error_different_student
        ArchiveReplaceFailure.WRONG_PASSWORD_OR_CORRUPTED -> R.string.archive_replace_error_wrong_password
        ArchiveReplaceFailure.INCOMPATIBLE_VERSION -> R.string.archive_replace_error_incompatible_version
        ArchiveReplaceFailure.INVALID_ARCHIVE -> R.string.archive_replace_error_invalid
        ArchiveReplaceFailure.NOT_INSTALLED -> R.string.archive_replace_error_not_installed
        ArchiveReplaceFailure.INTERRUPTED,
        ArchiveReplaceFailure.IMPORT_IN_PROGRESS,
        ArchiveReplaceFailure.NO_PENDING_REPLACEMENT -> R.string.archive_replace_error_interrupted
    }

    fun replaceFailureMessage(failure: ArchiveReplaceFailure, context: Context? = null): String =
        context?.getString(replaceFailureMessageRes(failure)) ?: when (failure) {
            ArchiveReplaceFailure.NOT_NEWER -> "This archive isn't newer than the current one. Your current archive wasn't changed."
            ArchiveReplaceFailure.DIFFERENT_SOURCE -> "This archive is from a different source. Your current archive wasn't changed."
            ArchiveReplaceFailure.DIFFERENT_STUDENT -> "This archive belongs to a different student. Your current archive wasn't changed."
            ArchiveReplaceFailure.WRONG_PASSWORD_OR_CORRUPTED -> "Incorrect password or corrupted file. Your current archive wasn't changed."
            ArchiveReplaceFailure.INCOMPATIBLE_VERSION -> "This archive is from an incompatible version of FineCoach. Your current archive wasn't changed."
            ArchiveReplaceFailure.INVALID_ARCHIVE -> "Not a valid training archive. Your current archive wasn't changed."
            ArchiveReplaceFailure.NOT_INSTALLED -> "Couldn't read the current archive. No replacement was made."
            ArchiveReplaceFailure.INTERRUPTED,
            ArchiveReplaceFailure.IMPORT_IN_PROGRESS,
            ArchiveReplaceFailure.NO_PENDING_REPLACEMENT -> "Replacement didn't complete. Your current archive wasn't changed."
        }

    fun fileDisplayName(
        rawName: String,
        locale: Locale = Locale.getDefault(),
        context: Context? = null,
    ): String {
        val match = fileDatePattern.find(rawName)
        if (match != null) {
            val year = match.groupValues[1].toIntOrNull()
            val month = match.groupValues[2].toIntOrNull()
            val day = match.groupValues[3].toIntOrNull()
            val date = if (year != null && month != null && day != null) {
                runCatching { LocalDate.of(year, month, day) }.getOrNull()
            } else null
            if (date != null) {
                val dayText = LocaleDateFormatting.monthDay(date, locale)
                return context?.getString(R.string.archive_import_file_display_name, dayText)
                    ?: "Training Archive · $dayText"
            }
        }
        return rawName
    }

    fun snapshotTime(instant: Instant, zone: ZoneId, locale: Locale = Locale.getDefault()): String =
        LocaleDateFormatting.fullDateTime(instant, zone, locale)

    fun sourceLine(sourceLabel: String, context: Context? = null): String =
        context?.getString(R.string.archive_source_value, sourceLabel) ?: "Source · $sourceLabel"

    fun contentSummary(modules: Set<ArchiveModule>, context: Context? = null): String {
        val items = buildList {
            if (ArchiveModule.displayName in modules || ArchiveModule.sex in modules) {
                add(context?.getString(R.string.archive_group_basic) ?: "Basic Info")
            }
            if (ArchiveModule.trainingRecords in modules) {
                add(context?.getString(R.string.archive_module_training_records) ?: "Training Records")
            }
            if (ArchiveModule.bodyData in modules) {
                add(context?.getString(R.string.archive_module_body_data) ?: "Body Data")
            }
            if (ArchiveModule.trends in modules) {
                add(context?.getString(R.string.archive_module_trends) ?: "Trends & PRs")
            }
            if (ArchiveModule.summaries in modules) {
                add(context?.getString(R.string.archive_module_summaries) ?: "Session Summaries")
            }
            if (ArchiveModule.exerciseInfo in modules) {
                add(context?.getString(R.string.archive_module_exercise_info) ?: "Exercise Info")
            }
        }
        val separator = context?.getString(R.string.common_list_separator) ?: ", "
        return items.joinToString(separator)
    }
}

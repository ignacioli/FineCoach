package com.ignacioli.finecoach.features.students

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.ApplicationError
import com.ignacioli.finecoach.core.application.ApplicationErrorCode
import com.ignacioli.finecoach.core.domain.common.BodyPart
import com.ignacioli.finecoach.core.domain.common.NormalizedName
import com.ignacioli.finecoach.core.domain.common.SessionID
import com.ignacioli.finecoach.core.domain.common.StudentID
import com.ignacioli.finecoach.core.domain.common.StudentSex
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

object StudentTestTags {
    const val STUDENT_LIST_ROOT = "studentList.root"
    const val STUDENT_LIST_SEGMENT = "studentList.segment"
    const val STUDENT_LIST_SEARCH = "studentList.search"
    const val STUDENT_LIST_EMPTY = "studentList.empty"
    const val STUDENT_LIST_EMPTY_ADD = "studentList.emptyAdd"
    const val STUDENT_LIST_ADD = "studentList.add"
    const val STUDENT_LIST_ARCHIVED = "studentList.archived"
    const val STUDENT_LIST_IN_PROGRESS = "studentList.inProgress"
    const val STUDENT_LIST_ERROR = "studentList.error"

    const val ARCHIVED_LIST_ROOT = "studentArchived.root"
    const val ARCHIVED_HEADER = "studentArchived"
    const val ARCHIVED_HEADER_BACK = "studentArchived-back"
    const val ARCHIVED_ERROR = "studentArchived.error"

    const val EDITOR_ROOT = "studentEditor.root"
    const val EDITOR_HEADER = "studentEditor"
    const val EDITOR_HEADER_BACK = "studentEditor-back"
    const val EDITOR_ROW_NAME = "studentEditor.row.displayName"
    const val EDITOR_ROW_SEX = "studentEditor.row.sex"
    const val EDITOR_ROW_GOAL = "studentEditor.row.trainingGoal"
    const val EDITOR_ROW_PHONE = "studentEditor.row.phone"
    const val EDITOR_ROW_WECHAT = "studentEditor.row.wechat"
    const val EDITOR_ROW_PRIVATE_NOTE = "studentEditor.row.privateCoachNote"
    const val EDITOR_ROW_INJURY_NOTES = "studentEditor.row.injuryNotes"
    const val EDITOR_NAME = "studentEditor.displayName"
    const val EDITOR_SEX_MALE = "studentEditor.sex.male"
    const val EDITOR_SEX_FEMALE = "studentEditor.sex.female"
    const val EDITOR_SEX_OTHER = "studentEditor.sex.other"
    const val EDITOR_SEX_UNDISCLOSED = "studentEditor.sex.undisclosed"
    const val EDITOR_GOAL = "studentEditor.trainingGoal"
    const val EDITOR_PHONE = "studentEditor.phone"
    const val EDITOR_WECHAT = "studentEditor.wechat"
    const val EDITOR_PRIVATE_NOTE = "studentEditor.privateCoachNote"
    const val EDITOR_INJURY_NOTES = "studentEditor.injuryNotes"
    const val EDITOR_NAME_ERROR = "studentEditor.nameError"
    const val EDITOR_SEX_ERROR = "studentEditor.sexError"
    const val EDITOR_SAVE_ERROR = "studentEditor.saveError"
    const val EDITOR_SAVE = "studentEditor.save"
    const val EDITOR_SKIP = "studentEditor.skip"

    const val DETAIL_ROOT = "studentDetail.root"
    const val DETAIL_HEADER = "studentDetail"
    const val DETAIL_HEADER_BACK = "studentDetail-back"
    const val DETAIL_HEADER_EDIT = "studentDetail-trailing"
    const val DETAIL_ERROR = "studentDetail.error"
    const val DETAIL_ARCHIVED_STATUS = "studentDetail.archivedStatus"
    const val DETAIL_CONTINUE_TRAINING = "studentDetail.continueTraining"
    const val DETAIL_COURSE_PACKAGES = "studentDetail.coursePackages"
    const val DETAIL_RECENT_TRAINING = "studentDetail.recentTraining"
    const val DETAIL_HISTORY = "studentDetail.history"
    const val DETAIL_PROFILE_SEX = "studentDetail.profile.sex"
    const val DETAIL_PROFILE_PHONE = "studentDetail.profile.phone"
    const val DETAIL_PROFILE_WECHAT = "studentDetail.profile.wechat"
    const val DETAIL_PROFILE_PRIVATE_NOTE = "studentDetail.profile.privateNote"
    const val DETAIL_NOTES_FOLD = "studentDetail.injuryNotesFold"
    const val DETAIL_NOTES_BODY = "studentDetail.injuryNotesBody"
    const val DETAIL_START_TRAINING = "studentDetail.startTraining"
    const val DETAIL_RESTORE = "studentDetail.restore"
    const val DETAIL_ARCHIVE = "studentDetail.archive"
    const val DETAIL_DELETE = "studentDetail.delete"

    const val ARCHIVE_ROOT = "studentArchive.root"
    const val ARCHIVE_ERROR = "studentArchive.error"
    const val ARCHIVE_CONFIRM = "archive.confirm"
    const val ARCHIVE_CANCEL = "student.archive.cancel"

    const val DELETE_ROOT = "deleteStudent.root"
    const val DELETE_BLOCKED = "deleteStudent.blocked"
    const val DELETE_CONTINUE_TRAINING = "deleteStudent.continueTraining"
    const val DELETE_BACK_TO_DETAIL = "deleteStudent.backToDetail"
    const val DELETE_NAME = "deleteStudent.confirmName"
    const val DELETE_ERROR = "deleteStudent.error"
    const val DELETE_RETRY = "deleteStudent.retry"
    const val DELETE_CONFIRM = "deleteStudent.confirm"
    const val DELETE_CANCEL = "student.delete.cancel"
    const val DELETE_DONE = "deleteStudent.done"
    const val DELETE_BACK_TO_LIST = "deleteStudent.backToList"

    fun studentRow(studentID: StudentID): String = "studentList.row.${studentID.value}"

    fun studentListInProgressRow(studentID: StudentID): String =
        "studentList.inProgress.${studentID.value}"

    fun studentListRestore(studentID: StudentID): String =
        "studentList.restore.${studentID.value}"

    fun sexIdentifier(sex: StudentSex): String = when (sex) {
        StudentSex.male -> EDITOR_SEX_MALE
        StudentSex.female -> EDITOR_SEX_FEMALE
        StudentSex.other -> EDITOR_SEX_OTHER
        StudentSex.undisclosed -> EDITOR_SEX_UNDISCLOSED
    }
}

object StudentSexPresentation {
    @Composable
    fun title(sex: StudentSex): String = stringResource(
        when (sex) {
            StudentSex.male -> R.string.student_sex_male
            StudentSex.female -> R.string.student_sex_female
            StudentSex.other -> R.string.student_sex_other
            StudentSex.undisclosed -> R.string.student_sex_undisclosed
        },
    )

    fun title(sex: StudentSex, locale: Locale): String = sex.displayName(locale)
}

enum class StudentUiErrorKind(@StringRes val resId: Int) {
    Generic(R.string.student_error_generic),
    NameRequired(R.string.student_error_name_required),
    SexRequired(R.string.student_error_sex_required),
    TextTooLong(R.string.student_error_text_too_long),
    DeleteNameMismatch(R.string.student_error_delete_name_mismatch),
    DeleteAppointmentsLoad(R.string.student_error_delete_appointments_load),
}

data class StudentInProgressSummary(
    val sessionID: SessionID,
    val studentID: StudentID,
    val studentDisplayName: String,
    val startedAtUTC: Instant? = null,
    val trainingFocus: Set<BodyPart> = emptySet(),
) {
    fun elapsedMinutes(now: Instant): Long? =
        startedAtUTC?.let { start -> maxOf(0L, Duration.between(start, now).toMinutes()) }
}

data class StudentRecentSessionSummary(
    val sessionID: SessionID,
    val completedAtUTC: Instant,
    val trainingFocus: Set<BodyPart>,
    val completedSetCount: Int? = null,
)

object StudentPresentation {
    const val GENERIC_ERROR = "Couldn't complete that. Try again."
    const val NAME_REQUIRED_ERROR = "Enter a student name."
    const val SEX_REQUIRED_ERROR = "Select a sex."
    const val TEXT_TOO_LONG_ERROR = "Text is too long. Shorten it and try again."
    const val DELETE_NAME_MISMATCH_ERROR = "Display name doesn't match."
    const val DELETE_APPOINTMENTS_LOAD_ERROR = "Couldn't load affected appointments. Try again."

    fun errorKind(error: ApplicationError): StudentUiErrorKind = when (error.code) {
        ApplicationErrorCode.emptyText -> StudentUiErrorKind.NameRequired
        ApplicationErrorCode.textTooLong -> StudentUiErrorKind.TextTooLong
        else -> StudentUiErrorKind.Generic
    }

    fun joinedBodyParts(
        parts: Set<BodyPart>,
        locale: Locale,
        separator: String = if (AppLocale.isSimplifiedChinese(locale)) "、" else ", ",
    ): String? {
        if (parts.isEmpty()) return null
        return BodyPart.entries
            .filter { it in parts }
            .joinToString(separator) { it.displayName(locale) }
    }

    fun joinedBodyParts(parts: Set<BodyPart>, separator: String = ", "): String? =
        joinedBodyParts(parts, Locale.ENGLISH, separator)

    @Composable
    fun focusText(parts: Set<BodyPart>): String {
        val locale = AppLocale.currentLocale()
        val names = joinedBodyParts(parts, locale, stringResource(R.string.common_list_separator))
            ?: return stringResource(R.string.student_focus_none)
        return stringResource(R.string.student_focus_value, names)
    }

    fun packageRemainingText(balance: Long): String =
        if (balance == 1L) "1 credit left" else "$balance credits left"

    @Composable
    fun trainingBarText(summary: StudentInProgressSummary, now: Instant): String {
        val minutes = summary.elapsedMinutes(now)
            ?: return stringResource(R.string.student_training_bar_plain, summary.studentDisplayName)
        return stringResource(R.string.student_training_bar_elapsed, summary.studentDisplayName, minutes)
    }

    @Composable
    fun heroTitle(studentDisplayName: String, focus: Set<BodyPart>): String {
        val locale = AppLocale.currentLocale()
        val names = joinedBodyParts(focus, locale, stringResource(R.string.common_list_separator))
            ?: return studentDisplayName
        return "$studentDisplayName · $names"
    }

    @Composable
    fun heroElapsedSubtitle(summary: StudentInProgressSummary, now: Instant): String {
        val minutes = summary.elapsedMinutes(now) ?: return ""
        return stringResource(R.string.today_elapsed_minutes, minutes)
    }

    fun monthDay(instant: Instant, zoneId: ZoneId, locale: Locale = Locale.getDefault()): String =
        LocaleDateFormatting.monthDay(instant.atZone(zoneId).toLocalDate(), locale)

    @Composable
    fun archivedOnText(updatedAtUTC: Instant, zoneId: ZoneId): String {
        val locale = AppLocale.currentLocale()
        return stringResource(R.string.student_archived_on, monthDay(updatedAtUTC, zoneId, locale))
    }

    @Composable
    fun goalText(trainingGoal: String?): String {
        val clean = trainingGoal?.takeIf { it.isNotEmpty() } ?: return stringResource(R.string.student_goal_none)
        return stringResource(R.string.student_goal_value, clean)
    }

    @Composable
    fun filledOrUnfilled(value: String?): String =
        value?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.student_unfilled)

    @Composable
    fun packageDetailText(totalCredits: Long, endDate: LocalDate?): String {
        val total = pluralStringResource(R.plurals.student_package_total_credits, totalCredits.toInt(), totalCredits)
        if (endDate == null) return total
        val locale = AppLocale.currentLocale()
        return "$total · ${stringResource(R.string.student_detail_package_valid_until, LocaleDateFormatting.monthDay(endDate, locale))}"
    }

    @Composable
    fun nextClassText(appointment: com.ignacioli.finecoach.core.domain.appointment.Appointment?): String {
        if (appointment == null) return stringResource(R.string.student_detail_next_class_none)
        val locale = AppLocale.currentLocale()
        val day = LocaleDateFormatting.monthDayWithWeekday(appointment.date, locale, bullet = false)
        val time = LocaleDateFormatting.hourMinute(appointment.startTime)
        val focus = joinedBodyParts(appointment.trainingFocus, locale, stringResource(R.string.common_list_separator))
        val base = "$day $time"
        return if (focus == null) base else "$base · $focus"
    }

    @Composable
    fun recentTrainingText(summary: StudentRecentSessionSummary?, zoneId: ZoneId): String {
        if (summary == null) return stringResource(R.string.student_detail_recent_training_none)
        val locale = AppLocale.currentLocale()
        val parts = mutableListOf(monthDay(summary.completedAtUTC, zoneId, locale))
        joinedBodyParts(summary.trainingFocus, locale, stringResource(R.string.common_list_separator))?.let { parts += it }
        summary.completedSetCount?.let { count ->
            parts += pluralStringResource(R.plurals.student_recent_completed_sets, count, count)
        }
        return parts.joinToString(" · ")
    }

    fun namesMatch(expectedDisplayName: String, typedName: String): Boolean {
        val normalizedTyped = try {
            NormalizedName.optional(typedName)?.value
        } catch (_: IllegalArgumentException) {
            null
        }
        return normalizedTyped != null && normalizedTyped == expectedDisplayName
    }

    fun errorMessage(error: ApplicationError): String = when (error.code) {
        ApplicationErrorCode.emptyText -> NAME_REQUIRED_ERROR
        ApplicationErrorCode.textTooLong -> TEXT_TOO_LONG_ERROR
        else -> GENERIC_ERROR
    }
}

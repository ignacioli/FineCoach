package com.ignacioli.finecoach.features.packages
import com.ignacioli.finecoach.core.presentation.AppLocale

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.ApplicationError
import com.ignacioli.finecoach.core.application.ApplicationErrorCode
import com.ignacioli.finecoach.core.application.CreditAdjustmentRecord
import com.ignacioli.finecoach.core.domain.common.CreditDirection
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/**
 * Date picker millis are UTC calendar days (AD-02): a UTC midnight must not
 * be read as the device-zone local date.
 */
internal fun localDateToUtcMillis(date: LocalDate): Long =
    date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun utcMillisToLocalDate(millis: Long): LocalDate =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
internal fun packageDisplayName(name: String?, startDate: LocalDate?): String {
    val trimmed = name?.trim().orEmpty()
    if (trimmed.isNotEmpty()) return trimmed
    if (startDate != null) return stringResource(R.string.package_dated_name, startDate.toString())
    return stringResource(R.string.package_default_name)
}

@Composable
internal fun packageDateText(date: LocalDate): String {
    val locale = AppLocale.currentLocale()
    return LocaleDateFormatting.fullDate(date, locale)
}

@Composable
internal fun packageValidity(endDate: LocalDate?): String =
    if (endDate == null) stringResource(R.string.package_no_expiration) else packageDateText(endDate)

@Composable
internal fun packageBalanceNote(balance: Long, total: Long): String =
    pluralStringResource(R.plurals.package_balance_note, balance.toInt(), balance, total)

@Composable
internal fun replacementWarning(name: String, balance: Long): String =
    pluralStringResource(R.plurals.package_replacement_warning, balance.toInt(), name, balance)

@Composable
internal fun replacementConfirmMessage(name: String, balance: Long): String =
    pluralStringResource(R.plurals.package_replacement_confirm_message, balance.toInt(), name, balance)

@StringRes
internal fun editorSaveMessageRes(error: ApplicationError): Int = when (error.code) {
    ApplicationErrorCode.invalidNumber -> R.string.package_credits_invalid
    else -> R.string.package_save_failed
}

@StringRes
internal fun manualSaveMessageRes(error: ApplicationError): Int = when (error.code) {
    ApplicationErrorCode.invalidState -> R.string.package_manual_negative_balance
    ApplicationErrorCode.emptyText -> R.string.package_manual_reason_required
    else -> R.string.package_save_failed
}

@Composable
internal fun adjustmentTitle(record: CreditAdjustmentRecord): String {
    val resId = if (record.direction == CreditDirection.debit) {
        R.plurals.package_adjustment_deducted
    } else {
        R.plurals.package_adjustment_added
    }
    return pluralStringResource(resId, record.amount.toInt(), record.amount)
}

@Composable
internal fun adjustmentReason(record: CreditAdjustmentRecord): String {
    val locale = AppLocale.currentLocale()
    val title = record.reasonKind.displayName(locale)
    val extra = record.reasonText?.trim().orEmpty()
    return if (extra.isEmpty()) title else "$title · $extra"
}

@Composable
internal fun adjustmentDay(instant: Instant, zoneID: ZoneId): String {
    val locale = AppLocale.currentLocale()
    return LocaleDateFormatting.monthDay(instant.atZone(zoneID).toLocalDate(), locale)
}

internal fun newestFirst(records: List<CreditAdjustmentRecord>): List<CreditAdjustmentRecord> =
    records.sortedWith(
        compareByDescending<CreditAdjustmentRecord> { it.createdAtUTC }
            .thenByDescending { it.creditAdjustmentID.value },
    )

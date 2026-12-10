package com.ignacioli.finecoach.core.presentation

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object LocaleDateFormatting {
    private val sundayFirstDays = listOf(
        DayOfWeek.SUNDAY,
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
    )

    private fun effectiveEnglishLocale(locale: Locale): Locale =
        if (locale.language.equals("en", ignoreCase = true)) locale else Locale.US

    private fun formatter(zhPattern: String, enPattern: String, locale: Locale): DateTimeFormatter =
        if (AppLocale.isSimplifiedChinese(locale)) {
            DateTimeFormatter.ofPattern(zhPattern, Locale.SIMPLIFIED_CHINESE)
        } else {
            DateTimeFormatter.ofPattern(enPattern, effectiveEnglishLocale(locale))
        }

    fun monthDayWithWeekday(
        date: LocalDate,
        locale: Locale = Locale.getDefault(),
        bullet: Boolean = true,
    ): String {
        val pattern = if (bullet) {
            formatter("M月d日 · EEE", "MMM d · EEE", locale)
        } else {
            formatter("M月d日 EEE", "MMM d EEE", locale)
        }
        return date.format(pattern)
    }

    fun monthDayWithWeekday(
        instant: Instant,
        zone: ZoneId,
        locale: Locale = Locale.getDefault(),
        bullet: Boolean = true,
    ): String = monthDayWithWeekday(instant.atZone(zone).toLocalDate(), locale, bullet)

    fun monthDayFullWeekday(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        if (AppLocale.isSimplifiedChinese(locale)) {
            date.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.SIMPLIFIED_CHINESE))
                .replace("星期", "周")
        } else {
            date.format(DateTimeFormatter.ofPattern("EEE, MMM d", effectiveEnglishLocale(locale)))
        }

    fun fullDate(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        date.format(formatter("uuuu年M月d日", "MMM d, uuuu", locale))

    fun fullDateTime(
        instant: Instant,
        zone: ZoneId,
        locale: Locale = Locale.getDefault(),
    ): String = formatter("uuuu年M月d日 HH:mm", "MMM d, uuuu HH:mm", locale)
        .withZone(zone)
        .format(instant)

    fun yearMonth(month: YearMonth, locale: Locale = Locale.getDefault()): String =
        month.format(formatter("uuuu年M月", "MMMM uuuu", locale))

    fun monthDay(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        date.format(formatter("M月d日", "MMM d", locale))

    fun shortWeekday(dayOfWeek: DayOfWeek, locale: Locale = Locale.getDefault()): String =
        if (AppLocale.isSimplifiedChinese(locale)) {
            when (dayOfWeek) {
                DayOfWeek.SUNDAY -> "日"
                DayOfWeek.MONDAY -> "一"
                DayOfWeek.TUESDAY -> "二"
                DayOfWeek.WEDNESDAY -> "三"
                DayOfWeek.THURSDAY -> "四"
                DayOfWeek.FRIDAY -> "五"
                DayOfWeek.SATURDAY -> "六"
            }
        } else {
            DateTimeFormatter.ofPattern("EEE", effectiveEnglishLocale(locale)).format(dayOfWeek)
        }

    fun weekdayHeadersSundayFirst(locale: Locale = Locale.getDefault()): List<String> =
        sundayFirstDays.map { shortWeekday(it, locale) }

    fun hourMinute(time: LocalTime): String =
        time.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))

    fun archiveFilePrefix(locale: Locale = Locale.getDefault()): String =
        if (AppLocale.isSimplifiedChinese(locale)) "FineCoach-档案-" else "FineCoach-Archive-"

    val archiveFilePrefixes: List<String> = listOf("FineCoach-档案-", "FineCoach-Archive-")
}

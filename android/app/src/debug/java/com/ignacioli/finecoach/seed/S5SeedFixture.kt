// fictional-data: relative local-date appointment times for S5 multi-scenario walkthrough only.
package com.ignacioli.finecoach.seed

import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Computes today's appointment times relative to seed install time without mutating row counts or base JSON. */
internal object S5SeedFixture {
    private const val APPT_SCHEDULED_1 = 20010
    private const val APPT_SCHEDULED_2 = 20020
    private const val APPT_SCHEDULED_3 = 20030
    private const val APPT_CANCELLED = 20040
    private const val APPT_ABSENT_CHARGED = 20050
    private const val APPT_ABSENT_NOT_CHARGED = 20060
    private const val APPT_IN_PROGRESS = 20080

    private const val LAST_MINUTE_OF_DAY = 23 * 60 + 59

    fun todayStartTime(id: Int, installTime: LocalTime, fallback: String): LocalTime {
        val nowMinute = installTime.truncatedTo(ChronoUnit.MINUTES).let { it.hour * 60 + it.minute }
        val scheduledMinutes = scheduledMinutesFor(nowMinute)
        val minuteOfDay = when (id) {
            APPT_IN_PROGRESS -> if (nowMinute >= 15) nowMinute - 15 else 0
            APPT_SCHEDULED_1 -> scheduledMinutes[0]
            APPT_SCHEDULED_2 -> scheduledMinutes[1]
            APPT_SCHEDULED_3 -> scheduledMinutes[2]
            APPT_CANCELLED -> resolvedMinute(nowMinute, offset = 0)
            APPT_ABSENT_CHARGED -> resolvedMinute(nowMinute, offset = 1)
            APPT_ABSENT_NOT_CHARGED -> resolvedMinute(nowMinute, offset = 2)
            else -> return LocalTime.parse(fallback)
        }
        return LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
    }

    private fun scheduledMinutesFor(nowMinute: Int): List<Int> = when {
        nowMinute <= 20 * 60 + 30 -> listOf(nowMinute + 60, nowMinute + 120, nowMinute + 180)
        nowMinute <= 23 * 60 + 44 -> {
            val step = (LAST_MINUTE_OF_DAY - nowMinute) / 4
            listOf(nowMinute + step, nowMinute + step * 2, nowMinute + step * 3)
        }
        else -> listOf(LAST_MINUTE_OF_DAY - 2, LAST_MINUTE_OF_DAY - 1, LAST_MINUTE_OF_DAY)
    }

    private fun resolvedMinute(nowMinute: Int, offset: Int): Int = when {
        nowMinute >= 180 -> nowMinute - 180 + offset * 60
        nowMinute >= 30 -> nowMinute - 30 + offset * 10
        else -> (LAST_MINUTE_OF_DAY - 5) + offset
    }
}

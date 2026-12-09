package com.ignacioli.finecoach.core.domain.training

import com.ignacioli.finecoach.core.domain.common.isSimplifiedChineseLocale
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

object DurationTextParser {
    private val fullChinesePattern = Regex("^(\\d+)\\s*分\\s*(\\d+)\\s*秒$")
    private val fullLatinPattern = Regex("^(\\d+)\\s*[mM]\\s*(\\d+)\\s*[sS]$")
    private val minutesOnlyPattern = Regex("^(\\d+)\\s*(?:分|[mM])$")
    private val secondsOnlyPattern = Regex("^(\\d+)\\s*(?:秒|[sS])$")

    private val sessionChinesePattern = Regex("^(\\d+)\\s*小时\\s*(\\d+)\\s*分(?:钟)?$")
    private val sessionLatinPattern = Regex("^(\\d+)\\s*[hH]\\s*(\\d+)\\s*[mM]$")
    private val sessionHoursPattern = Regex("^(\\d+)\\s*(?:小时|[hH])$")
    private val sessionMinutesPattern = Regex("^(\\d+)(?:\\s*(?:分钟|分|[mM]))?$")

    fun parseSessionDurationSeconds(text: String): String? {
        val trimmed = text.trim()
        val (hours, minutes) = when {
            sessionChinesePattern.matches(trimmed) -> {
                val m = sessionChinesePattern.find(trimmed) ?: return null
                Pair(m.groupValues[1].toIntOrNull() ?: return null, m.groupValues[2].toIntOrNull() ?: return null)
            }

            sessionLatinPattern.matches(trimmed) -> {
                val m = sessionLatinPattern.find(trimmed) ?: return null
                Pair(m.groupValues[1].toIntOrNull() ?: return null, m.groupValues[2].toIntOrNull() ?: return null)
            }

            sessionHoursPattern.matches(trimmed) -> {
                val m = sessionHoursPattern.find(trimmed) ?: return null
                Pair(m.groupValues[1].toIntOrNull() ?: return null, 0)
            }

            sessionMinutesPattern.matches(trimmed) -> {
                val m = sessionMinutesPattern.find(trimmed) ?: return null
                Pair(0, m.groupValues[1].toIntOrNull() ?: return null)
            }

            else -> return null
        }
        return combineSeconds(hours, minutes, 0)
    }

    fun formatSessionDurationForEditing(seconds: String, locale: Locale = Locale.getDefault()): String {
        val value = runCatching { DecimalValue.parse(seconds) }.getOrNull() ?: return ""
        if (value < DecimalValue.ZERO) {
            return ""
        }
        val roundedMinutes = value.decimal
            .divide(BigDecimal("60"), 0, RoundingMode.HALF_UP)
            .toLong()
        val hours = roundedMinutes / 60L
        val minutes = roundedMinutes % 60L
        return if (isSimplifiedChineseLocale(locale)) {
            when {
                hours > 0 && minutes > 0 -> "${hours} 小时 ${minutes} 分"
                hours > 0 -> "${hours} 小时"
                else -> "${minutes} 分"
            }
        } else {
            when {
                hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
                hours > 0 -> "${hours}h"
                else -> "${minutes}m"
            }
        }
    }

    fun parseSeconds(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        if (fullChinesePattern.matches(trimmed)) {
            val m = fullChinesePattern.find(trimmed) ?: return null
            val minutes = m.groupValues[1].toIntOrNull() ?: return null
            val seconds = m.groupValues[2].toIntOrNull() ?: return null
            return combineSeconds(0, minutes, seconds)
        }
        if (fullLatinPattern.matches(trimmed)) {
            val m = fullLatinPattern.find(trimmed) ?: return null
            val minutes = m.groupValues[1].toIntOrNull() ?: return null
            val seconds = m.groupValues[2].toIntOrNull() ?: return null
            return combineSeconds(0, minutes, seconds)
        }
        if (minutesOnlyPattern.matches(trimmed)) {
            val m = minutesOnlyPattern.find(trimmed) ?: return null
            val minutes = m.groupValues[1].toIntOrNull() ?: return null
            return combineSeconds(0, minutes, 0)
        }
        if (secondsOnlyPattern.matches(trimmed)) {
            val m = secondsOnlyPattern.find(trimmed) ?: return null
            return m.groupValues[1].toIntOrNull()?.toString()
        }
        return runCatching { DecimalValue.parse(trimmed).canonicalString }.getOrNull()
    }

    fun formatForEditing(secondsText: String?, locale: Locale = Locale.getDefault()): String {
        val text = secondsText ?: return ""
        val value = runCatching { DecimalValue.parse(text) }.getOrNull() ?: return ""
        if (value < DecimalValue.ZERO) {
            return text
        }
        val totalSeconds = value.decimal.toLong()
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return if (isSimplifiedChineseLocale(locale)) {
            when {
                minutes > 0 && seconds > 0 -> "${minutes} 分 ${seconds} 秒"
                minutes > 0 -> "${minutes} 分"
                else -> "${seconds} 秒"
            }
        } else {
            when {
                minutes > 0 && seconds > 0 -> "${minutes}m ${seconds}s"
                minutes > 0 -> "${minutes}m"
                else -> "${seconds}s"
            }
        }
    }

    private fun combineSeconds(hours: Int, minutes: Int, seconds: Int): String? {
        return try {
            val hourSeconds = Math.multiplyExact(hours, 3600)
            val minuteSeconds = Math.multiplyExact(minutes, 60)
            val total = Math.addExact(Math.addExact(hourSeconds, minuteSeconds), seconds)
            total.toString()
        } catch (_: ArithmeticException) {
            null
        }
    }
}

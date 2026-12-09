package com.ignacioli.finecoach.core.systementry

import com.ignacioli.finecoach.core.domain.common.isSimplifiedChineseLocale
import java.time.Duration
import java.time.Instant
import java.util.Locale

/** The complete notification allowlist. Never pass a Student or Session entity to a renderer. */
data class SessionActivityProjection(val exerciseName: String, val completedSetCount: Int, val restEndsAt: Instant?) {
    init { require(completedSetCount >= 0) }
    val title: String get() = title(Locale.getDefault())
    fun title(locale: Locale = Locale.getDefault()): String = exerciseName.ifEmpty { genericTitle(locale) }
    fun isOverdue(now: Instant): Boolean = restEndsAt?.let { it <= now } ?: false
    fun secondaryText(now: Instant, locale: Locale = Locale.getDefault()): String? {
        val zh = isSimplifiedChineseLocale(locale)
        return when {
            completedSetCount == 0 -> null
            restEndsAt == null -> if (zh) "已完成 $completedSetCount 组" else if (completedSetCount == 1) "1 set done" else "$completedSetCount sets done"
            isOverdue(now) -> if (zh) "第 $completedSetCount 组 · 休息结束" else "Set $completedSetCount · Rest ended"
            else -> if (zh) "第 $completedSetCount 组 · 休息" else "Set $completedSetCount · Rest"
        }
    }
    fun compactTrailingText(now: Instant, locale: Locale = Locale.getDefault()): String {
        val zh = isSimplifiedChineseLocale(locale)
        val end = restEndsAt ?: return if (zh) "$completedSetCount 组" else if (completedSetCount == 1) "1 set" else "$completedSetCount sets"
        val overdue = isOverdue(now)
        val duration = if (overdue) Duration.between(end, now) else Duration.between(now, end)
        val seconds = duration.seconds + if (!overdue && duration.nano > 0) 1 else 0
        return (if (overdue) "+" else "") + String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    }
    // AD-06: the system chronometer owns the resting chip; no extra static countdown.
    fun shortCriticalText(now: Instant, locale: Locale = Locale.getDefault()): String? {
        val zh = isSimplifiedChineseLocale(locale)
        return when {
            isOverdue(now) -> overdueTitle(locale)
            restEndsAt != null || completedSetCount == 0 -> null
            else -> if (zh) "$completedSetCount 组" else if (completedSetCount == 1) "1 set" else "$completedSetCount sets"
        }
    }
    companion object {
        const val GENERIC = "训练中"
        const val OVERDUE = "已超时"
        fun genericTitle(locale: Locale = Locale.getDefault()): String =
            if (isSimplifiedChineseLocale(locale)) GENERIC else "Session in Progress"
        fun overdueTitle(locale: Locale = Locale.getDefault()): String =
            if (isSimplifiedChineseLocale(locale)) OVERDUE else "Overdue"
        fun restEndBody(exerciseName: String?, locale: Locale = Locale.getDefault()): String {
            val ready = if (isSimplifiedChineseLocale(locale)) "可以开始下一组了" else "Ready for your next set"
            return if (exerciseName.isNullOrEmpty()) ready else "$exerciseName · $ready"
        }
    }
}

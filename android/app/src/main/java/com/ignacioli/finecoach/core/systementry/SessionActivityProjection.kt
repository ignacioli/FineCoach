package com.ignacioli.finecoach.core.systementry

import java.time.Duration
import java.time.Instant
import java.util.Locale

/** The complete notification allowlist. Never pass a Student or Session entity to a renderer. */
data class SessionActivityProjection(val exerciseName: String, val completedSetCount: Int, val restEndsAt: Instant?) {
    init { require(completedSetCount >= 0) }
    val title: String get() = exerciseName.ifEmpty { GENERIC }
    fun isOverdue(now: Instant): Boolean = restEndsAt?.let { it <= now } ?: false
    fun secondaryText(now: Instant): String? = when {
        completedSetCount == 0 -> null
        restEndsAt == null -> "已完成 $completedSetCount 组"
        isOverdue(now) -> "第 $completedSetCount 组 · 休息结束"
        else -> "第 $completedSetCount 组 · 休息"
    }
    fun compactTrailingText(now: Instant): String {
        val end = restEndsAt ?: return "$completedSetCount 组"
        val overdue = isOverdue(now)
        val duration = if (overdue) Duration.between(end, now) else Duration.between(now, end)
        val seconds = duration.seconds + if (!overdue && duration.nano > 0) 1 else 0
        return (if (overdue) "+" else "") + String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    }
    // AD-06: the system chronometer owns the resting chip; no extra static countdown.
    fun shortCriticalText(now: Instant): String? = when {
        isOverdue(now) -> OVERDUE
        restEndsAt != null || completedSetCount == 0 -> null
        else -> "$completedSetCount 组"
    }
    companion object {
        const val GENERIC = "训练中"
        const val OVERDUE = "已超时"
        fun restEndBody(exerciseName: String?): String =
            if (exerciseName.isNullOrEmpty()) "可以开始下一组了" else "$exerciseName · 可以开始下一组了"
    }
}

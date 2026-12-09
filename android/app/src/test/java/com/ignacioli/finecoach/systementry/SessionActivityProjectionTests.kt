// fictional-data: invented exercises and sensitive canaries; never real people.
package com.ignacioli.finecoach.systementry

import com.ignacioli.finecoach.core.systementry.SessionActivityProjection
import java.time.Instant
import java.util.Locale
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class SessionActivityProjectionTests {
    private var previousLocale: Locale? = null

    @Before fun lockChineseLocale() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.SIMPLIFIED_CHINESE)
    }

    @After fun restoreLocale() {
        previousLocale?.let(Locale::setDefault)
    }
    private val now = Instant.parse("2026-12-05T08:00:00Z")
    @Test fun fourStatesAndDeadlineBoundary() {
        val empty = SessionActivityProjection("", 0, null)
        assertEquals("训练中", empty.title); assertNull(empty.secondaryText(now)); assertNull(empty.shortCriticalText(now))
        val training = SessionActivityProjection("虚构深蹲", 2, null)
        assertEquals("已完成 2 组", training.secondaryText(now)); assertEquals("2 组", training.shortCriticalText(now))
        val rest = training.copy(restEndsAt = now.plusSeconds(1))
        assertEquals("第 2 组 · 休息", rest.secondaryText(now)); assertFalse(rest.isOverdue(now))
        assertEquals("第 2 组 · 休息结束", rest.secondaryText(now.plusSeconds(1)))
        assertEquals("已超时", rest.shortCriticalText(now.plusSeconds(1)))
    }
    @Test fun allowlistCannotCarrySensitiveStudentOrSetValues() {
        val sensitive = mapOf("name" to "虚构学生甲", "sex" to "虚构性别", "package" to "虚构课包", "balance" to "虚构余额",
            "expiry" to "虚构期限", "body" to "虚构身体", "injury" to "虚构伤病", "note" to "虚构备注",
            "cancellation" to "虚构取消", "insight" to "虚构洞察", "weight" to "虚构重量", "reps" to "虚构次数", "duration" to "虚构时长")
        assertEquals(setOf("exerciseName", "completedSetCount", "restEndsAt"),
            SessionActivityProjection::class.java.declaredFields.filterNot { java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.toSet())
        val p = SessionActivityProjection("虚构深蹲", 2, now)
        val rendered = listOf(p.title, p.secondaryText(now), p.shortCriticalText(now), p.compactTrailingText(now)).joinToString()
        sensitive.values.forEach { assertFalse(rendered.contains(it)) }
    }
    @Test fun compactRoundsRestUpAndOverdueDown() {
        assertEquals("0:01", SessionActivityProjection("", 1, now.plusMillis(1)).compactTrailingText(now))
        assertEquals("+0:00", SessionActivityProjection("", 1, now.minusMillis(999)).compactTrailingText(now))
        assertEquals("+1:01", SessionActivityProjection("", 1, now.minusSeconds(61)).compactTrailingText(now))
        assertThrows(IllegalArgumentException::class.java) { SessionActivityProjection("", -1, null) }
    }
}

package com.ignacioli.finecoach.features.session

import androidx.compose.runtime.*
import com.ignacioli.finecoach.core.application.AppClock
import com.ignacioli.finecoach.core.domain.common.SessionID
import com.ignacioli.finecoach.core.domain.common.SessionExerciseID
import java.time.Duration
import java.time.Instant

/** Only opaque identifiers, rest deadline and the allowlisted exercise name reach the adapter. */
interface RestNotificationScheduler {
    fun replace(sessionID: SessionID, endsAt: Instant)
    fun replace(sessionID: SessionID, endsAt: Instant, exerciseName: String) { replace(sessionID, endsAt) }
    fun clear(sessionID: SessionID) { cancel(sessionID) }
    fun cancel(sessionID: SessionID)
}

class RestTimerStore(private val clock: AppClock, var notifications: RestNotificationScheduler? = null) {
    private val entries = mutableStateMapOf<SessionID, Instant>()
    private val exerciseNames = mutableMapOf<SessionID, String>()
    private val selected = mutableStateMapOf<SessionID, SessionExerciseID>()
    fun selectExercise(id: SessionID, exerciseID: SessionExerciseID) { selected[id] = exerciseID }
    fun selectedExercise(id: SessionID): SessionExerciseID? = selected[id]
    fun snapshot(): Pair<Map<SessionID, Instant>, Map<SessionID, SessionExerciseID>> = entries.toMap() to selected.toMap()
    fun end(id: SessionID): Instant? = entries[id]
    fun rescheduleAll() { entries.keys.toList().forEach(::sync) }
    fun start(id: SessionID, exerciseName: String = "") { exerciseNames[id] = exerciseName; entries[id] = clock.now().plusSeconds(120); sync(id) }
    fun adjust(id: SessionID, seconds: Long) {
        require(seconds == 15L || seconds == -15L)
        val end = entries[id] ?: return
        entries[id] = maxOf(clock.now(), end.plusSeconds(seconds)); sync(id)
    }
    fun clear(id: SessionID) { entries.remove(id); exerciseNames.remove(id); notifications?.clear(id) }
    fun remaining(id: SessionID): Long = entries[id]?.let {
        val delta = Duration.between(clock.now(), it)
        if (delta.isNegative || delta.isZero) 0L else delta.seconds + if (delta.nano > 0) 1 else 0
    } ?: 0L
    private fun sync(id: SessionID) {
        val end = entries[id]
        if (end != null && end > clock.now()) notifications?.replace(id, end, exerciseNames[id].orEmpty()) else notifications?.cancel(id)
    }
}

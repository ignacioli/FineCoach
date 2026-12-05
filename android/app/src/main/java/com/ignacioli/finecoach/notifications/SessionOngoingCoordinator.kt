package com.ignacioli.finecoach.notifications

import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.SessionState
import com.ignacioli.finecoach.core.systementry.SessionActivityProjection
import com.ignacioli.finecoach.features.session.RestTimerStore

/** Reads only committed repository content. Failed reads never masquerade as an empty active set. */
class SessionOngoingCoordinator(
    private val sessions: SessionRepositoryPort,
    private val rests: RestTimerStore,
    private val notifications: SessionOngoingNotifications,
    private val clock: AppClock,
) {
    suspend fun reconcile(state: InstallState = InstallState.COACH) {
        if (state != InstallState.COACH) { notifications.cleanup(emptySet()); return }
        val active = when (val result = sessions.listActiveSessions()) {
            is ApplicationResult.Failure -> return
            is ApplicationResult.Success -> result.value
        }
        val contents = active.map { snapshot ->
            val content = when (val result = sessions.loadContent(snapshot.sessionID)) {
                is ApplicationResult.Failure -> return
                is ApplicationResult.Success -> result.value ?: return
            }
            snapshot.sessionID to content
        }
        val live = contents.filter { it.second.session.state == SessionState.inProgress }
        notifications.cleanup(live.map { it.first }.toSet())
        live.forEach { (id, content) ->
            val selected = rests.selectedExercise(id)
            val exercise = content.exercises.firstOrNull { it.sessionExerciseID == selected } ?: content.exercises.lastOrNull()
            notifications.publish(id, SessionActivityProjection(exercise?.displayNameSnapshot.orEmpty(),
                exercise?.sets?.count { it.state == com.ignacioli.finecoach.core.domain.common.SetRecordingState.completed } ?: 0,
                rests.end(id) ?: notifications.recoverRestEnd(id, clock.now())), clock.now())
        }
    }
}

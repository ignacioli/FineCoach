package com.ignacioli.finecoach.core.application

import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.training.*
import com.ignacioli.finecoach.core.domain.progress.SessionGains
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Optional single-transaction fast path returning completed sessions (order unspecified; callers sort) implemented by concrete repositories; test spies on HistoryRepositoryPort fall back safely. */
interface HistoryCompletedContentPort {
    suspend fun listCompletedContents(studentID: StudentID): ApplicationResult<List<SessionContentRecord>>
}

/** One history snapshot feeds both gains and the existing last-performance lookup. */
class ProgressUseCases(private val history: HistoryRepositoryPort, private val sessions: SessionRepositoryPort,
    private val assisted: suspend () -> ApplicationResult<Set<StableExerciseID>> = { ApplicationResult.Success(emptySet()) }) {
    data class Snapshot(val completed: List<CompletedSession>, val last: LastExercisePerformanceLookup,
        val assisted: Set<StableExerciseID> = emptySet())
    suspend fun load(
        studentID: StudentID,
        displayName: NormalizedName = defaultStudentDisplayName(),
    ): ApplicationResult<Snapshot> = withContext(Dispatchers.IO) {
        val fast = (history as? HistoryCompletedContentPort)?.listCompletedContents(studentID)
        val contents = when (fast) {
            is ApplicationResult.Failure -> return@withContext fast
            is ApplicationResult.Success -> fast.value
            null -> {
                val rows = when (val result = history.list(HistoryQuery(studentID = studentID))) {
                    is ApplicationResult.Failure -> return@withContext result
                    is ApplicationResult.Success -> result.value
                }
                val loaded = mutableListOf<SessionContentRecord>()
                for (row in rows) {
                    val content = when (val result = sessions.loadContent(row.sessionID)) {
                        is ApplicationResult.Failure -> return@withContext result
                        is ApplicationResult.Success -> result.value ?: return@withContext ApplicationResult.Failure(ApplicationError(ApplicationErrorCode.notFound))
                    }
                    loaded += content
                }
                loaded
            }
        }
        val domain = mutableListOf<Session>()
        for (content in contents) {
            try { domain += content.toDomain().session } catch (e: DomainException) {
                return@withContext ApplicationResult.Failure(ApplicationError(ApplicationErrorCode.valueOf(e.error.name)))
            } catch (_: IllegalArgumentException) {
                return@withContext ApplicationResult.Failure(ApplicationError(ApplicationErrorCode.incompatibleInput))
            }
        }
        val completed = domain.map { CompletedSession.make(it, displayName) }.sortedWith(SessionGains.completedOrder)
        val assistedIDs = when (val result = assisted()) {
            is ApplicationResult.Failure -> return@withContext result
            is ApplicationResult.Success -> result.value
        }
        ApplicationResult.Success(Snapshot(completed, LastExercisePerformanceLookup(domain), assistedIDs))
    }
    fun gains(current: Session, snapshot: Snapshot, zone: ZoneId, assisted: Set<StableExerciseID> = snapshot.assisted) =
        SessionGains.evaluate(current, snapshot.completed, zone, assisted)

    companion object {
        private fun defaultStudentDisplayName(): NormalizedName =
            NormalizedName.parse("Student")
    }
}

package com.ignacioli.finecoach.core.application

import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.student.*
import com.ignacioli.finecoach.core.domain.insight.*
import com.ignacioli.finecoach.core.domain.training.CompletedSession
import java.time.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Reads authoritative ledger balances; evaluates and publishes one immutable snapshot off the UI thread. */
class InsightUseCases(
    private val students: StudentRepositoryPort,
    private val progress: ProgressUseCases,
    private val appointments: AppointmentRepositoryPort,
    private val credits: CreditUseCases,
    private val assistedIDs: suspend () -> ApplicationResult<Set<StableExerciseID>>,
    private val activeSnoozes: (Instant, ZoneId) -> Set<String>,
    private val persistSnooze: ((Insight, Instant, ZoneId) -> ApplicationResult<Unit>)? = null,
    private val persistUnsnooze: ((Insight) -> ApplicationResult<Unit>)? = null,
    private val readNudgePlayed: () -> Boolean = { true },
    private val persistNudgePlayed: () -> ApplicationResult<Unit> = { ApplicationResult.Success(Unit) },
) {
    suspend fun load(now: Instant, zone: ZoneId, studentID: StudentID? = null): ApplicationResult<List<Insight>> = withContext(Dispatchers.IO) {
        val records = when (val r = students.list(StudentQuery())) {
            is ApplicationResult.Failure -> return@withContext r
            is ApplicationResult.Success -> r.value.filter { it.lifecycle == StudentLifecycle.active && (studentID == null || it.studentID == studentID) }
        }
        val today = now.atZone(zone).toLocalDate()
        val domain = mutableListOf<Student>(); val history = mutableListOf<CompletedSession>()
        val packages = mutableMapOf<StudentID, InsightEngine.PackageBalance>()
        val (studentData, bookedResult, assistedResult) = coroutineScope {
            val perStudent = records.map { record ->
                async {
                    val student = StudentDraft(record.displayName, record.sex).makeStudent(record.studentID, record.createdAtUTC)
                    val progressResult = progress.load(record.studentID, student.displayName)
                    if (progressResult is ApplicationResult.Failure) return@async Triple(student, progressResult, null)
                    val activeResult = credits.activePackage(record.studentID, today)
                    if (activeResult is ApplicationResult.Failure) return@async Triple(student, activeResult, null)
                    val active = (activeResult as ApplicationResult.Success).value
                    val pkgBalance = if (active != null) {
                        when (val balanceResult = credits.balance(record.studentID, active.coursePackageID, today)) {
                            is ApplicationResult.Failure -> return@async Triple(student, balanceResult, null)
                            is ApplicationResult.Success -> InsightEngine.PackageBalance(balanceResult.value, active.endDate)
                        }
                    } else null
                    Triple(student, progressResult, pkgBalance)
                }
            }
            val bookedDeferred = async { appointments.all() }
            val assistedDeferred = async { assistedIDs() }
            Triple(perStudent.awaitAll(), bookedDeferred.await(), assistedDeferred.await())
        }
        for ((student, outcome, pkgBalance) in studentData) {
            when (outcome) {
                is ApplicationResult.Failure -> return@withContext outcome
                is ApplicationResult.Success -> {
                    domain += student
                    history += outcome.value.completed
                    if (pkgBalance != null) packages[student.studentID] = pkgBalance
                }
            }
        }
        val booked = when (bookedResult) {
            is ApplicationResult.Failure -> return@withContext bookedResult
            is ApplicationResult.Success -> bookedResult.value
        }
        val assisted = when (assistedResult) {
            is ApplicationResult.Failure -> return@withContext assistedResult
            is ApplicationResult.Success -> assistedResult.value
        }
        ApplicationResult.Success(InsightEngine.evaluate(InsightEngine.Input(domain, packages, booked, history, activeSnoozes(now, zone), assisted), now, zone))
    }

    suspend fun nudgePlayed(): Boolean = withContext(Dispatchers.IO) { readNudgePlayed() }

    suspend fun markNudgePlayed(): ApplicationResult<Unit> = withContext(Dispatchers.IO) { persistNudgePlayed() }

    suspend fun snooze(insight: Insight, now: Instant, zone: ZoneId): ApplicationResult<Unit> = withContext(Dispatchers.IO) {
        persistSnooze?.invoke(insight, now, zone) ?: ApplicationResult.Failure(ApplicationError(ApplicationErrorCode.persistenceFailed))
    }

    suspend fun unsnooze(insight: Insight): ApplicationResult<Unit> = withContext(Dispatchers.IO) {
        persistUnsnooze?.invoke(insight) ?: ApplicationResult.Failure(ApplicationError(ApplicationErrorCode.persistenceFailed))
    }
}

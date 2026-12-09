// fictional-data: synthetic students, packages, ledger adjustments and sessions only.
package com.ignacioli.finecoach

import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.features.students.StudentListViewModel
import com.ignacioli.finecoach.features.students.StudentPresentation
import com.ignacioli.finecoach.storage.repository.*
import java.lang.reflect.Proxy
import java.time.ZoneId
import java.util.UUID
import com.ignacioli.finecoach.storage.dao.T007PackageDao
import com.ignacioli.finecoach.storage.dao.PackageClaimListRow
import com.ignacioli.finecoach.storage.entity.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class StudentListBatchTests {
    @Test fun conflictingStudentSessionsAreOmittedWithoutDroppingOtherStudents() {
        val f = T008Fixture()
        try { f.test {
            for (index in 1..2) f.student(index)
            val conflicting = f.start(1)
            val normal = f.start(2)
            val duplicate = requireNotNull(f.db.s1Dao().findSession(UUID.fromString(conflicting.sessionID.value)))
                .copy(id = UUID.fromString(f.ids.newSessionID().value))
            f.db.s1Dao().insert(duplicate)
            f.db.s1Dao().insert(SessionTrainingFocusEntity(UUID.fromString(normal.sessionID.value), BodyPart.chest))
            val sessions = f.sessions
            assertTrue(sessions.listActiveSessions() is ApplicationResult.Failure)
            val records = f.ok(sessions.activeRecords())
            assertTrue(records == listOf(ActiveSessionListRecord(normal.sessionID, normal.studentID,
                normal.startedAtUTC, setOf(BodyPart.chest))))
            val model = StudentListViewModel(StudentUseCases(StudentRepository(f.db, f.clock), f.clock, f.ids),
                sessionRepository = sessions, clock = f.clock)
            model.reload()
            assertEquals(1, model.uiState.inProgress.size)
            assertTrue(model.uiState.inProgress.single().sessionID == normal.sessionID)
            assertTrue(model.uiState.inProgress.single().studentID == normal.studentID)
        } } finally { f.close() }
    }

    @Test fun defaultProjectionPropagatesStorageFailureInsteadOfReturningPartialFocus() {
        val f = T008Fixture()
        try { f.test {
            for (index in 1..2) { f.student(index); f.start(index) }
            val delegate = f.sessions
            val snapshots = f.ok(delegate.listActiveSessions())
            val failure = ApplicationResult.Failure(ApplicationError(ApplicationErrorCode.persistenceFailed, "synthetic"))
            val port = object : SessionRepositoryPort by delegate {
                override suspend fun activeRecords() = super<SessionRepositoryPort>.activeRecords()
                override suspend fun find(sessionID: SessionID): ApplicationResult<SessionRecord?> =
                    if (sessionID == snapshots.last().sessionID) failure else delegate.find(sessionID)
            }
            assertSame(failure, port.activeRecords())
            val model = StudentListViewModel(StudentUseCases(StudentRepository(f.db, f.clock), f.clock, f.ids),
                sessionRepository = port, clock = f.clock)
            model.reload()
            assertTrue(model.uiState.inProgress.isEmpty())
        } } finally { f.close() }
    }

    @Test fun defaultProjectionIsolatesDomainValidationFailuresToTheirOwnFocus() {
        val f = T008Fixture()
        try { f.test {
            val rows = (1..2).map { index ->
                f.student(index)
                f.start(index).also {
                    f.db.s1Dao().insert(SessionTrainingFocusEntity(UUID.fromString(it.sessionID.value), BodyPart.chest))
                }
            }
            val delegate = f.sessions
            for (code in com.ignacioli.finecoach.core.domain.training.DomainError.entries) {
                val port = object : SessionRepositoryPort by delegate {
                    override suspend fun activeRecords() = super<SessionRepositoryPort>.activeRecords()
                    override suspend fun find(sessionID: SessionID): ApplicationResult<SessionRecord?> =
                        if (sessionID == rows.first().sessionID) ApplicationResult.Failure(
                            ApplicationError(ApplicationErrorCode.valueOf(code.name))) else delegate.find(sessionID)
                }
                val records = f.ok(port.activeRecords())
                assertEquals(2, records.size)
                assertTrue(records.single { it.sessionID == rows.first().sessionID }.trainingFocus.isEmpty())
                assertTrue(records.single { it.sessionID == rows.last().sessionID }.trainingFocus == setOf(BodyPart.chest))
            }
        } } finally { f.close() }
    }

    @Test fun corruptClaimOnlyRemovesItsOwnBalanceAndMatchesIndividualQueries() {
        val f = T008Fixture()
        try { f.test {
            val zone = ZoneId.of("Asia/Shanghai")
            val repo = CoursePackageRepository(f.db, f.clock, f.ids, zone)
            val credits = CreditUseCases(repo, f.clock, f.ids, zone)
            val packages = (1..3).map { index ->
                f.student(index)
                (f.ok(credits.createActivePackage(f.studentID(index), null, 12)) as SaveCoursePackageResult.Saved).record
            }
            f.db.openHelper.writableDatabase.execSQL("UPDATE active_package_claims SET packageID = ? WHERE studentID = ?",
                arrayOf(packages[1].coursePackageID.value, f.studentID(1).value))
            val today = f.clock.today(zone)
            val expected = (1..3).associate { index ->
                val id = f.studentID(index)
                val pkg = (credits.activePackage(id, today) as? ApplicationResult.Success)?.value
                id to pkg?.let { (credits.balance(id, it.coursePackageID, today) as? ApplicationResult.Success)?.value }
                    ?.let(StudentPresentation::packageRemainingText)
            }
            val model = StudentListViewModel(StudentUseCases(StudentRepository(f.db, f.clock), f.clock, f.ids),
                creditUseCases = credits, clock = f.clock, zoneId = zone)
            model.reload()
            assertNull(model.uiState.rowInfo[f.studentID(1)]?.trailing)
            for (index in 2..3) assertNotNull(model.uiState.rowInfo[f.studentID(index)]?.trailing)
            assertTrue(expected == model.uiState.rowInfo.mapValues { it.value.trailing })
            f.db.openHelper.writableDatabase.execSQL("UPDATE active_package_claims SET packageID = ? WHERE studentID = ?",
                arrayOf(packages[0].coursePackageID.value, f.studentID(1).value))
            f.db.openHelper.writableDatabase.execSQL("UPDATE course_packages SET totalCredits = 0 WHERE id = ?",
                arrayOf(packages[0].coursePackageID.value))
            assertTrue(credits.activePackage(f.studentID(1), today) is ApplicationResult.Failure)
            model.reload()
            assertNull(model.uiState.rowInfo[f.studentID(1)]?.trailing)
            for (index in 2..3) assertTrue(expected[f.studentID(index)] == model.uiState.rowInfo[f.studentID(index)]?.trailing)
            f.db.close()
            f.error(ApplicationErrorCode.persistenceFailed, repo.activePackages(expected.keys, today))
        } } finally { f.close() }
    }

    @Test fun thousandIDsUseAtMostThreeQueriesPerBatchAndMatchIndividualResults() {
        val f = T008Fixture()
        try { f.test {
            f.db.runInTransaction {
                for (index in 1..1000) {
                    f.student(index)
                    val student = UUID.fromString(f.studentID(index).value)
                    val pkg = UUID(0, 10000L + index)
                    f.db.s1Dao().insert(CoursePackageEntity(pkg, student, null, 12, 12, null, null,
                        CoursePackageStatus.active, f.now, f.now))
                    f.db.s1Dao().insert(ActivePackageClaimEntity(student, pkg))
                }
            }
            val calls = mutableMapOf<String, Int>()
            val sizes = mutableListOf<Int>()
            val delegate = f.db.t007PackageDao()
            val dao = object : T007PackageDao by counting(T007PackageDao::class.java, delegate, calls) {
                override fun activeClaims(ids: List<UUID>): List<PackageClaimListRow> {
                    sizes.add(ids.size)
                    // Count the actual Room query alongside the other two batch queries.
                    calls["claims"] = calls.getOrDefault("claims", 0) + 1
                    return delegate.activeClaims(ids)
                }
            }
            val zone = ZoneId.of("Asia/Shanghai")
            val repo = CoursePackageRepository(f.db, f.clock, f.ids, zone, packageDao = dao)
            val ids = (1..1000).map(f::studentID).toSet()
            val today = f.clock.today(zone)
            val batch = f.ok(repo.activePackages(ids, today))
            assertEquals(1000, batch.size)
            assertTrue(sizes.all { it in 1..900 })
            assertEquals(listOf(900, 100), sizes)
            assertTrue(calls.values.sum() <= ((ids.size + 899) / 900) * 3)
            assertEquals(6, calls.values.sum())
            val individual = CoursePackageRepository(f.db, f.clock, f.ids, zone)
            for (id in ids) assertTrue(batch[id] == f.ok(individual.active(id, today)))
            calls.clear()
            assertTrue(f.ok(repo.activePackages(emptySet(), today)).isEmpty())
            assertTrue(calls.isEmpty())
        } } finally { f.close() }
    }

    @Test fun invalidSearchUsesOriginalRepositoryErrorAndCustomPortMapping() {
        val f = T008Fixture()
        try { f.test {
            f.student(1)
            val invalid = "x".repeat(ValidatedText.maximumUTF8Bytes + 1)
            val repository = StudentRepository(f.db, f.clock)
            val oldResult = StudentUseCases(repository, f.clock, f.ids).list(StudentQuery(searchText = invalid))
            assertTrue(oldResult is ApplicationResult.Failure)
            val expected = StudentPresentation.errorMessage((oldResult as ApplicationResult.Failure).error)
            assertEquals(StudentPresentation.GENERIC_ERROR, expected)
            val model = StudentListViewModel(StudentUseCases(repository, f.clock, f.ids))
            model.updateQuery(invalid)
            assertEquals(expected, model.uiState.errorMessage)
            val custom = object : StudentRepositoryPort by repository {
                override suspend fun list(query: StudentQuery): ApplicationResult<List<StudentRecord>> =
                    if (query.searchText == invalid) ApplicationResult.Failure(ApplicationError(ApplicationErrorCode.textTooLong))
                    else repository.list(query)
            }
            val customModel = StudentListViewModel(StudentUseCases(custom, f.clock, f.ids))
            customModel.updateQuery(invalid)
            assertEquals(StudentPresentation.errorMessage(ApplicationError(ApplicationErrorCode.textTooLong)), customModel.uiState.errorMessage)
        } } finally { f.close() }
    }

    @Test fun invalidSessionPointerOnlyDropsItsOwnFocusAndSharesStrictValidation() {
        val f = T008Fixture()
        try { f.test {
            for (index in 1..3) f.student(index)
            val sessions = f.sessions
            val rows = (1..2).map { index ->
                val row = f.start(index)
                f.db.s1Dao().insert(SessionTrainingFocusEntity(UUID.fromString(row.sessionID.value), BodyPart.chest))
                row
            }
            f.db.openHelper.writableDatabase.execSQL("UPDATE active_session_pointers SET `key` = ? WHERE sessionID = ?",
                arrayOf(f.studentID(3).value, rows[0].sessionID.value))
            f.error(ApplicationErrorCode.invalidState, sessions.listActiveSessions())
            val bulk = f.ok(sessions.activeRecords())
            assertEquals(2, bulk.size)
            assertTrue(bulk.first { it.sessionID == rows[0].sessionID }.trainingFocus.isEmpty())
            assertEquals(setOf(BodyPart.chest), bulk.first { it.sessionID == rows[1].sessionID }.trainingFocus)
            val model = StudentListViewModel(StudentUseCases(StudentRepository(f.db, f.clock), f.clock, f.ids),
                sessionRepository = sessions, clock = f.clock)
            model.reload()
            assertEquals(2, model.uiState.inProgress.size)
            assertTrue(model.uiState.inProgress.first { it.sessionID == rows[0].sessionID }.trainingFocus.isEmpty())
            f.db.openHelper.writableDatabase.execSQL("UPDATE active_session_pointers SET `key` = ? WHERE sessionID = ?",
                arrayOf(f.studentID(1).value, rows[0].sessionID.value))
            f.db.openHelper.writableDatabase.execSQL("UPDATE sessions SET elapsedSeconds = ? WHERE id = ?",
                arrayOf("1E${ValidatedText.maximumUTF8Bytes}", rows[0].sessionID.value))
            assertTrue(sessions.find(rows[0].sessionID) is ApplicationResult.Failure)
            val invalidRecord = f.ok(sessions.activeRecords())
            assertEquals(2, invalidRecord.size)
            assertTrue(invalidRecord.first { it.sessionID == rows[0].sessionID }.trainingFocus.isEmpty())
            assertEquals(setOf(BodyPart.chest), invalidRecord.first { it.sessionID == rows[1].sessionID }.trainingFocus)
            f.db.close()
            f.error(ApplicationErrorCode.persistenceFailed, sessions.activeRecords())
        } } finally { f.close() }
    }
    @Suppress("UNCHECKED_CAST")
    private fun <T> counting(type: Class<T>, delegate: T, calls: MutableMap<String, Int>): T =
        Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
            val key = "${type.simpleName}.${method.name}"
            calls[key] = calls.getOrDefault(key, 0) + 1
            try { method.invoke(delegate, *args.orEmpty()) }
            catch (error: java.lang.reflect.InvocationTargetException) { throw error.targetException }
        } as T

    private fun reloadCalls(count: Int): Map<String, Int> {
        val f = T008Fixture()
        try {
            val calls = mutableMapOf<String, Int>()
            f.test {
                val zone = ZoneId.of("Asia/Shanghai")
                val packages = CoursePackageRepository(f.db, f.clock, f.ids, zone)
                val credits = CreditUseCases(packages, f.clock, f.ids, zone)
                for (index in 1..count) {
                    f.student(index)
                    check(credits.createActivePackage(f.studentID(index), null, 12) is ApplicationResult.Success)
                    f.start(index)
                }
                val students = StudentUseCases(counting(StudentRepositoryPort::class.java, StudentRepository(f.db, f.clock), calls), f.clock, f.ids)
                val countedCredits = CreditUseCases(counting(CoursePackageRepositoryPort::class.java, packages, calls), f.clock, f.ids, zone)
                val model = StudentListViewModel(students, sessionRepository = counting(SessionRepositoryPort::class.java, f.sessions, calls),
                    creditUseCases = countedCredits, clock = f.clock, zoneId = zone)
                model.reload()
                assertEquals(count, model.uiState.students.size)
                assertEquals(count, model.uiState.inProgress.size)
                assertEquals(count, model.uiState.rowInfo.size)
            }
            return calls
        } finally { f.close() }
    }
    @Test fun reloadRepositoryCallsAreIndependentOfStudentAndActiveSessionCounts() {
        val expected = mapOf("StudentRepositoryPort.list" to 1, "CoursePackageRepositoryPort.activePackages" to 1,
            "SessionRepositoryPort.activeRecords" to 1)
        assertEquals(expected, reloadCalls(1))
        assertEquals(expected, reloadCalls(50))
    }

    @Test fun batchMatchesIndividualPackagesBalancesAndArchivedInProgressStudents() {
        val f = T008Fixture()
        try { f.test {
            val zone = ZoneId.of("Asia/Shanghai")
            val repo = CoursePackageRepository(f.db, f.clock, f.ids, zone)
            val credits = CreditUseCases(repo, f.clock, f.ids, zone)
            val studentRepo = StudentRepository(f.db, f.clock)
            for (index in 1..5) f.student(index)
            val today = f.clock.today(zone)
            for (index in listOf(1, 2, 4, 5)) {
                val id = f.studentID(index)
                val old = f.ok(credits.createActivePackage(id, null, 12)) as SaveCoursePackageResult.Saved
                f.ok(credits.endPackage(old.record.coursePackageID))
                val current = f.ok(credits.createActivePackage(id, null, 20,
                    endDate = if (index == 2) today.minusDays(1) else today.plusDays(1))) as SaveCoursePackageResult.Saved
                f.ok(credits.recordManualCorrection(current.record.coursePackageID, CreditDirection.debit, 3, "虚构调整"))
            }
            for (index in listOf(1, 4, 5)) f.start(index)
            f.ok(studentRepo.archive(f.studentID(4)))
            val ids = (1..5).map(f::studentID).toSet()
            val batch = f.ok(repo.activePackages(ids, today))
            val balances = f.ok(credits.activePackageBalances(ids, today))
            for (id in ids) {
                val single = f.ok(credits.activePackage(id, today))
                assertTrue(single == batch[id])
                val balance = single?.let { f.ok(credits.balance(id, it.coursePackageID, today)) }
                assertTrue(balance == balances[id])
            }
            val sessions = f.sessions
            val records = f.ok(sessions.activeRecords())
            val singleRecords = f.ok(sessions.listActiveSessions()).map { snapshot ->
                val record = requireNotNull(f.ok(sessions.find(snapshot.sessionID)))
                ActiveSessionListRecord(record.sessionID, record.studentID, record.startedAtUTC, record.trainingFocus)
            }
            assertTrue(singleRecords == records)
            val model = StudentListViewModel(StudentUseCases(studentRepo, f.clock, f.ids), sessionRepository = sessions,
                creditUseCases = credits, clock = f.clock, zoneId = zone)
            model.reload()
            assertEquals(1, model.uiState.archivedCount)
            assertEquals(3, model.uiState.inProgress.size)
            assertTrue(model.uiState.inProgress.any { it.studentID == f.studentID(4) })
            for (student in model.uiState.students) assertTrue(model.uiState.rowInfo[student.studentID]?.trailing ==
                balances[student.studentID]?.let(StudentPresentation::packageRemainingText))
            model.updateQuery("虚构学员1")
            val expected = f.ok(studentRepo.list(StudentQuery(searchText = "虚构学员1")))
            assertTrue(expected == model.uiState.students)
        } } finally { f.close() }
    }
}

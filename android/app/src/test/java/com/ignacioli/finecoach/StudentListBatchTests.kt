// fictional-data: synthetic students, packages, ledger adjustments and sessions only.
package com.ignacioli.finecoach

import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.features.students.StudentListViewModel
import com.ignacioli.finecoach.features.students.StudentPresentation
import com.ignacioli.finecoach.storage.repository.*
import java.lang.reflect.Proxy
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class StudentListBatchTests {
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
            val singleRecords = f.ok(sessions.listActiveSessions()).map { f.ok(sessions.find(it.sessionID)) }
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

#if DEBUG
    import CoreData
    import XCTest

    @testable import FineCoach

    final class StudentPersistenceTests: XCTestCase {
        private let firstID = StableUUID(UUID(uuidString: "11111111-1111-4111-8111-111111111111")!)
        private let secondID = StableUUID(UUID(uuidString: "22222222-2222-4222-8222-222222222222")!)
        private let now = Date(timeIntervalSince1970: 1_700_000_000)

        func testFullFieldRoundTripAndRestartSearch() async throws {
            let directory = try TemporaryProtectedDirectory()
            let storeURL = directory.url.appendingPathComponent("generation/FineCoach.sqlite")
            let clock = TestClock(utcDate: now)
            let ids = TestIDGenerator(ids: [firstID.rawValue, secondID.rawValue])

            do {
                let controller = try PersistenceController(storeURL: storeURL)
                let useCases = StudentUseCases(
                    repository: CoreDataStudentRepository(writer: controller.writer),
                    clock: clock,
                    ids: ids
                )
                let created = try await useCases.create(
                    draft: StudentDraft(
                        displayName: "林青",
                        sex: .female,
                        trainingGoal: "提升基础力量",
                        injuryNotes: "合成测试备注：保持动作节奏。",
                        privateCoachNote: "晚班",
                        phone: "13800001111",
                        wechatID: "linqing_test"
                    )
                )
                XCTAssertEqual(created.id, firstID)
                try await controller.shutdownForTesting()
            }

            let reopened = try PersistenceController(storeURL: storeURL)
            let useCases = StudentUseCases(
                repository: CoreDataStudentRepository(writer: reopened.writer),
                clock: clock,
                ids: ids
            )
            let found = try await useCases.searchActive(query: "林")
            XCTAssertEqual(found.count, 1)
            let student = try XCTUnwrap(found.first)
            XCTAssertEqual(student.id, firstID)
            XCTAssertEqual(student.displayName.value, "林青")
            XCTAssertEqual(student.sex, .female)
            XCTAssertEqual(student.trainingGoal?.value, "提升基础力量")
            XCTAssertEqual(student.injuryNotes?.value, "合成测试备注：保持动作节奏。")
            XCTAssertEqual(student.privateCoachNote?.value, "晚班")
            XCTAssertEqual(student.phone?.value, "13800001111")
            XCTAssertEqual(student.wechatID?.value, "linqing_test")
            try await reopened.shutdownForTesting()
        }

        func testSameDisplayNamePersistsAsDistinctStableIDs() async throws {
            let environment = try makeUseCases(ids: [firstID.rawValue, secondID.rawValue])
            _ = try await environment.useCases.create(
                draft: StudentDraft(displayName: "林林", sex: .other, privateCoachNote: "工作室午班")
            )
            _ = try await environment.useCases.create(
                draft: StudentDraft(displayName: "林林", sex: .female, privateCoachNote: "晚间私教")
            )

            let results = try await environment.useCases.searchActive(query: "林林")
            XCTAssertEqual(results.map(\.id), [firstID, secondID])
            XCTAssertEqual(Set(results.map(\.privateCoachNote?.value)), ["工作室午班", "晚间私教"])
            try await environment.controller.shutdownForTesting()
        }

        func testArchiveIsHiddenFromActiveSearchAndCanBeRestored() async throws {
            let environment = try makeUseCases(ids: [firstID.rawValue])
            let created = try await environment.useCases.create(
                draft: StudentDraft(displayName: "周宁", sex: .male)
            )
            _ = try await environment.useCases.archive(id: created.id)
            let hidden = try await environment.useCases.searchActive(query: "")
            XCTAssertTrue(hidden.isEmpty)
            let archived = try await environment.useCases.listArchived()
            XCTAssertEqual(archived.map(\.id), [firstID])
            XCTAssertFalse(archived[0].canStartSession())

            _ = try await environment.useCases.restore(id: created.id)
            let restored = try await environment.useCases.searchActive(query: "周")
            XCTAssertEqual(restored.map(\.id), [firstID])
            let remainingArchived = try await environment.useCases.listArchived()
            XCTAssertTrue(remainingArchived.isEmpty)
            try await environment.controller.shutdownForTesting()
        }

        func testDeleteBlockedByInProgressSessionRollsBackManagedData() async throws {
            let environment = try makeUseCases(ids: [firstID.rawValue])
            let created = try await environment.useCases.create(
                draft: StudentDraft(displayName: "林青", sex: .female)
            )
            try await insertSession(
                studentID: created.id.rawValue,
                sessionID: UUID(uuidString: "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")!,
                state: "inProgress",
                writer: environment.controller.writer
            )

            do {
                try await environment.useCases.delete(id: created.id, confirmedDisplayName: "林青")
                XCTFail("Expected in-progress delete to fail")
            } catch DomainError.invalidState {
                // expected
            }

            let remaining = try await environment.useCases.student(id: created.id)
            XCTAssertEqual(remaining.displayName.value, "林青")
            let impact = try await environment.useCases.deletionImpact(id: created.id)
            XCTAssertTrue(impact.hasInProgressSession)
            try await environment.controller.shutdownForTesting()
        }

        func testConfirmedDeleteCascadesManagedSessionsAndMismatchedNameKeepsData() async throws {
            let environment = try makeUseCases(ids: [firstID.rawValue])
            let created = try await environment.useCases.create(
                draft: StudentDraft(displayName: "林青", sex: .female, trainingGoal: "提升基础力量")
            )
            try await insertSession(
                studentID: created.id.rawValue,
                sessionID: UUID(uuidString: "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb")!,
                state: "completed",
                writer: environment.controller.writer
            )

            do {
                try await environment.useCases.delete(id: created.id, confirmedDisplayName: "别人")
                XCTFail("Expected confirmation mismatch to fail")
            } catch DomainError.invalidState {
                // expected
            }
            let stillPresent = try await environment.useCases.student(id: created.id)
            XCTAssertEqual(stillPresent.id, created.id)
            let remainingSessions = try await sessionCount(
                studentID: created.id.rawValue,
                writer: environment.controller.writer
            )
            XCTAssertEqual(remainingSessions, 1)

            try await environment.useCases.delete(id: created.id, confirmedDisplayName: " 林青 ")
            do {
                _ = try await environment.useCases.student(id: created.id)
                XCTFail("Deleted student should not remain as a business row")
            } catch DomainError.notFound {
                // expected
            }
            let cascaded = try await sessionCount(
                studentID: created.id.rawValue,
                writer: environment.controller.writer
            )
            XCTAssertEqual(cascaded, 0)
            try await environment.controller.shutdownForTesting()
        }

        func testWriterSaveFailureRollsBackStudentCreate() async throws {
            let directory = try TemporaryProtectedDirectory()
            let storeURL = directory.url.appendingPathComponent("generation/FineCoach.sqlite")
            let injector = TestFaultInjector(failingPoints: [.persistenceWriterSave])
            let controller = try PersistenceController(
                storeURL: storeURL,
                faultInjectionBoundary: FaultInjectionBoundary(injector: injector)
            )
            let useCases = StudentUseCases(
                repository: CoreDataStudentRepository(writer: controller.writer),
                clock: TestClock(utcDate: now),
                ids: TestIDGenerator(ids: [firstID.rawValue])
            )

            do {
                _ = try await useCases.create(draft: StudentDraft(displayName: "林青", sex: .female))
                XCTFail("Expected injected save failure")
            } catch FaultInjectionError.injected(.persistenceWriterSave) {
                // expected
            }

            try await controller.shutdownForTesting()
            let healthy = try PersistenceController(storeURL: storeURL)
            let healthyUseCases = StudentUseCases(
                repository: CoreDataStudentRepository(writer: healthy.writer),
                clock: TestClock(utcDate: now),
                ids: TestIDGenerator(ids: [secondID.rawValue])
            )
            let healthyResults = try await healthyUseCases.searchActive(query: "")
            XCTAssertTrue(healthyResults.isEmpty)
            try await healthy.shutdownForTesting()
        }

        private struct Environment {
            let directory: TemporaryProtectedDirectory
            let controller: PersistenceController
            let useCases: StudentUseCases
        }

        private func makeUseCases(ids: [UUID]) throws -> Environment {
            let directory = try TemporaryProtectedDirectory()
            let storeURL = directory.url.appendingPathComponent("generation/FineCoach.sqlite")
            let controller = try PersistenceController(storeURL: storeURL)
            let useCases = StudentUseCases(
                repository: CoreDataStudentRepository(writer: controller.writer),
                clock: TestClock(utcDate: now),
                ids: TestIDGenerator(ids: ids)
            )
            return Environment(directory: directory, controller: controller, useCases: useCases)
        }

        private func insertSession(
            studentID: UUID,
            sessionID: UUID,
            state: String,
            writer: PersistenceWriter
        ) async throws {
            let timestamp = now
            try await writer.transaction { context in
                let request = NSFetchRequest<NSManagedObject>(entityName: "StudentMO")
                request.predicate = NSPredicate(format: "id == %@", studentID as CVarArg)
                request.fetchLimit = 1
                guard let student = try context.fetch(request).first else {
                    throw DomainError.notFound
                }
                let session = NSEntityDescription.insertNewObject(forEntityName: "SessionMO", into: context)
                session.setValue(sessionID, forKey: "id")
                session.setValue(studentID, forKey: "studentID")
                session.setValue(state, forKey: "state")
                session.setValue(timestamp, forKey: "startedAtUTC")
                session.setValue(timestamp, forKey: "lastCheckpointUTC")
                session.setValue(Decimal(0), forKey: "elapsedSeconds")
                session.setValue(false, forKey: "durationNeedsReview")
                session.setValue(Int64(1), forKey: "revision")
                session.setValue(timestamp, forKey: "createdAtUTC")
                session.setValue(timestamp, forKey: "updatedAtUTC")
                if state == "completed" {
                    session.setValue(timestamp, forKey: "completedAtUTC")
                }
                session.setValue(student, forKey: "student")
            }
        }

        private func sessionCount(studentID: UUID, writer: PersistenceWriter) async throws -> Int {
            try await writer.read { context in
                let request = NSFetchRequest<NSManagedObject>(entityName: "SessionMO")
                request.predicate = NSPredicate(format: "studentID == %@", studentID as CVarArg)
                return try context.count(for: request)
            }
        }
    }
    /// IOS-101-D02: real SQLite stores, including reopen evidence for deletions
    /// and rollback. Fixtures are deliberately fictional.
    /// Keep lifecycle tests and their instance helpers on the same actor.
    @MainActor
    final class StudentSchedulingDeletionTests: XCTestCase {
        private let now = Date(timeIntervalSince1970: 1_700_000_000)
        private let date = try! LocalDate(year: 2026, month: 1, day: 5)
        private let studentID = StableUUID(UUID())
        private let otherID = StableUUID(UUID())
        private let orphanID = StableUUID(UUID())

        private struct Fixture {
            let directory: TemporaryProtectedDirectory
            let controller: PersistenceController
            let notifications: FakeNotificationScheduling
            let snapshots: FakeWidgetSnapshotPublisher
            let students: StudentUseCases
        }

        private func makeFixture(injector: TestFaultInjector = TestFaultInjector()) throws -> Fixture {
            let directory = try TemporaryProtectedDirectory()
            let controller = try PersistenceController(
                storeURL: directory.url.appendingPathComponent("store/FineCoach.sqlite"),
                faultInjectionBoundary: FaultInjectionBoundary(injector: injector))
            let notifications = FakeNotificationScheduling()
            let snapshots = FakeWidgetSnapshotPublisher()
            return Fixture(
                directory: directory, controller: controller, notifications: notifications, snapshots: snapshots,
                students: makeStudents(writer: controller.writer, notifications: notifications, snapshots: snapshots))
        }

        private func makeStudents(
            writer: PersistenceWriter, notifications: FakeNotificationScheduling, snapshots: FakeWidgetSnapshotPublisher
        ) -> StudentUseCases {
            StudentUseCases(
                repository: CoreDataStudentRepository(writer: writer), clock: TestClock(utcDate: now),
                ids: TestIDGenerator(ids: []), widgetSnapshots: snapshots,
                notifications: NotificationScheduler(
                    notificationCenter: notifications,
                    calendarProvider: TestCalendarProvider(timeZone: TimeZone(identifier: "UTC")!)))
        }

        private func seedStudent(_ id: StableUUID, writer: PersistenceWriter, archived: Bool = false) async throws {
            let repository = CoreDataStudentRepository(writer: writer)
            let student = try await repository.create(
                StudentDraft(displayName: "虚构学员", sex: .undisclosed).makeStudent(id: id, now: now))
            if archived { _ = try await repository.archive(student, now: now) }
        }

        /// Includes ended series and every Appointment status, plus a standalone
        /// row, so neither status nor series membership can narrow deletion.
        private func seedScheduling(
            studentID: StableUUID, writer: PersistenceWriter, notifications: FakeNotificationScheduling
        ) async throws -> [Appointment] {
            let repository = CoreDataAppointmentRepository(writer: writer)
            let series = try RecurrenceSeries(
                id: StableUUID(UUID()), studentID: studentID, intervalDays: .everyWeek,
                termination: .repeatCount(5), defaultStartTime: LocalTime(hour: 9, minute: 0),
                status: .ended, createdAtUTC: now, updatedAtUTC: now)
            let statuses: [AppointmentStatus] = [.scheduled, .completed, .cancelled, .absent, .inProgress]
            var appointments = try statuses.map { status in
                try Appointment(
                    id: StableUUID(UUID()), studentID: studentID, seriesID: series.id,
                    date: date, startTime: LocalTime(hour: 9, minute: 0), status: status,
                    absentCreditChoice: status == .absent ? .charged : nil, createdAtUTC: now, updatedAtUTC: now)
            }
            try await repository.createSeries(series: series, appointments: appointments)
            let activeSeries = try RecurrenceSeries(
                id: StableUUID(UUID()), studentID: studentID, intervalDays: .everyWeek,
                termination: .repeatCount(1), defaultStartTime: LocalTime(hour: 11, minute: 0),
                createdAtUTC: now, updatedAtUTC: now)
            let activeAppointment = try Appointment(
                id: StableUUID(UUID()), studentID: studentID, seriesID: activeSeries.id,
                date: date, startTime: LocalTime(hour: 11, minute: 0), createdAtUTC: now, updatedAtUTC: now)
            try await repository.createSeries(series: activeSeries, appointments: [activeAppointment])
            appointments.append(activeAppointment)
            let standalone = try await repository.create(
                Appointment(
                    id: StableUUID(UUID()), studentID: studentID, seriesID: nil,
                    date: date, startTime: LocalTime(hour: 10, minute: 0), createdAtUTC: now, updatedAtUTC: now))
            appointments.append(standalone)
            // Seed stale requests for every status to verify all identifiers
            // are removed, not just currently scheduled reminders.
            for appointment in appointments {
                try await notifications.schedule(
                    NotificationRequestDescriptor(
                        identifier: AppointmentNotificationIdentifier.make(appointmentID: appointment.id),
                        title: "训练提醒", body: "合成提醒", fireDate: now))
            }
            return appointments
        }

        private func schedulingIDs(writer: PersistenceWriter, entity: String) async throws -> Set<UUID> {
            try await writer.read { context in
                Set(
                    try context.fetch(NSFetchRequest<NSManagedObject>(entityName: entity)).map {
                        try XCTUnwrap($0.value(forKey: "id") as? UUID)
                    })
            }
        }

        private func marker(writer: PersistenceWriter) async throws -> String? {
            try await writer.read { context in
                try StudentManagedObjectMapping.settingValue(
                    key: CoreDataStudentRepository.orphanSchedulingCleanupKey, in: context)
            }
        }

        private func seedLedger(
            writer: PersistenceWriter, appointments: [Appointment]
        ) async throws -> (CoursePackage, [CreditAdjustment]) {
            let package = try CoursePackage(
                id: StableUUID(UUID()), studentID: appointments[0].studentID, totalCredits: 10,
                remainingCreditsCache: 8, createdAtUTC: now, updatedAtUTC: now)
            let adjustments = try [CreditReasonKind.sessionComplete, .appointmentAbsent].enumerated().map {
                index, reason in
                try CreditAdjustment(
                    id: StableUUID(UUID()), packageID: package.id, direction: .debit, amount: 1,
                    reasonKind: reason, linkedAppointmentID: appointments[index == 0 ? 1 : 3].id,
                    sourceEventKey: "synthetic-\(index)", createdAtUTC: now)
            }
            try await writer.transaction { context in
                let object = NSEntityDescription.insertNewObject(forEntityName: "CoursePackageMO", into: context)
                CoursePackageManagedObjectMapping.apply(package, to: object)
                for adjustment in adjustments {
                    let row = NSEntityDescription.insertNewObject(forEntityName: "CreditAdjustmentMO", into: context)
                    CoursePackageManagedObjectMapping.apply(adjustment, to: row)
                    row.setValue(object, forKey: "package")
                }
            }
            return (package, adjustments)
        }

        private func assertLedger(
            _ expected: (CoursePackage, [CreditAdjustment]), writer: PersistenceWriter
        ) async throws {
            let actual = try await writer.read { context in
                let package = try CoursePackageManagedObjectMapping.makePackage(
                    from: CoursePackageManagedObjectMapping.requirePackage(id: expected.0.id.rawValue, in: context))
                let adjustments = try CoursePackageManagedObjectMapping.fetchAdjustments(
                    packageID: expected.0.id.rawValue, in: context
                ).map {
                    try CoursePackageManagedObjectMapping.makeAdjustment(from: $0)
                }
                return (package, adjustments)
            }
            XCTAssertEqual(actual.0, expected.0)
            XCTAssertEqual(Set(actual.1), Set(expected.1))
            XCTAssertEqual(CreditLedger.balance(totalCredits: actual.0.totalCredits, adjustments: actual.1), 8)
        }

        func testDeleteRemovesAllSchedulingAndOnlyItsRemindersPreservingLedgerAfterRestart() async throws {
            let fixture = try makeFixture()
            try await seedStudent(studentID, writer: fixture.controller.writer)
            try await seedStudent(otherID, writer: fixture.controller.writer)
            let deleted = try await seedScheduling(
                studentID: studentID, writer: fixture.controller.writer, notifications: fixture.notifications)
            let kept = try await seedScheduling(
                studentID: otherID, writer: fixture.controller.writer, notifications: fixture.notifications)
            let ledger = try await seedLedger(writer: fixture.controller.writer, appointments: deleted)
            try await fixture.students.delete(id: studentID, confirmedDisplayName: "虚构学员")
            let pending = await fixture.notifications.scheduled
            XCTAssertEqual(
                Set(pending.keys), Set(kept.map { AppointmentNotificationIdentifier.make(appointmentID: $0.id) }))
            let refreshes = await fixture.snapshots.refreshCount
            XCTAssertEqual(refreshes, 1)
            let storeURL = fixture.controller.storeURL
            try await fixture.controller.shutdownForTesting()
            let reopened = try PersistenceController(storeURL: storeURL)
            let studentIDs = try await schedulingIDs(writer: reopened.writer, entity: "StudentMO")
            let appointmentIDs = try await schedulingIDs(writer: reopened.writer, entity: "AppointmentMO")
            let seriesIDs = try await schedulingIDs(writer: reopened.writer, entity: "RecurrenceSeriesMO")
            XCTAssertEqual(studentIDs, [otherID.rawValue])
            XCTAssertEqual(appointmentIDs, Set(kept.map { $0.id.rawValue }))
            XCTAssertEqual(seriesIDs, Set(kept.compactMap { $0.seriesID?.rawValue }))
            try await assertLedger(ledger, writer: reopened.writer)
            try await reopened.shutdownForTesting()
        }

        func testRejectedAndSaveFailedDeletionsKeepStudentSchedulingAndReminders() async throws {
            for failure in ["confirmation", "activeSession", "save"] {
                let injector = TestFaultInjector()
                let fixture = try makeFixture(injector: injector)
                try await seedStudent(studentID, writer: fixture.controller.writer)
                let appointments = try await seedScheduling(
                    studentID: studentID, writer: fixture.controller.writer, notifications: fixture.notifications)
                if failure == "activeSession" {
                    try await CoreDataStudentRepository(writer: fixture.controller.writer)
                        .insertInProgressSessionForTesting(
                            studentID: studentID, sessionID: UUID(), now: now)
                }
                if failure == "save" { injector.setFailure(at: .persistenceWriterSave, enabled: true) }
                let pendingBefore = await fixture.notifications.scheduled
                do {
                    try await fixture.students.delete(
                        id: studentID, confirmedDisplayName: failure == "confirmation" ? "不匹配" : "虚构学员")
                    XCTFail("Expected rejected deletion")
                } catch DomainError.invalidState {
                    XCTAssertNotEqual(failure, "save")
                } catch FaultInjectionError.injected(.persistenceWriterSave) {
                    XCTAssertEqual(failure, "save")
                }
                let pendingAfter = await fixture.notifications.scheduled
                XCTAssertEqual(pendingAfter, pendingBefore)
                let refreshes = await fixture.snapshots.refreshCount
                XCTAssertEqual(refreshes, 0)
                let storeURL = fixture.controller.storeURL
                try await fixture.controller.shutdownForTesting()
                let reopened = try PersistenceController(storeURL: storeURL)
                let students = try await schedulingIDs(writer: reopened.writer, entity: "StudentMO")
                let rows = try await schedulingIDs(writer: reopened.writer, entity: "AppointmentMO")
                let series = try await schedulingIDs(writer: reopened.writer, entity: "RecurrenceSeriesMO")
                XCTAssertEqual(students, [studentID.rawValue])
                XCTAssertEqual(rows, Set(appointments.map { $0.id.rawValue }))
                XCTAssertEqual(series, Set(appointments.compactMap { $0.seriesID?.rawValue }))
                try await reopened.shutdownForTesting()
            }
        }

        func testOrphanCleanupPreservesActiveAndArchivedRowsAndSkipsSecondLaunch() async throws {
            let fixture = try makeFixture()
            try await seedStudent(studentID, writer: fixture.controller.writer)
            try await seedStudent(otherID, writer: fixture.controller.writer, archived: true)
            let active = try await seedScheduling(
                studentID: studentID, writer: fixture.controller.writer, notifications: fixture.notifications)
            let archived = try await seedScheduling(
                studentID: otherID, writer: fixture.controller.writer, notifications: fixture.notifications)
            let orphan = try await seedScheduling(
                studentID: orphanID, writer: fixture.controller.writer, notifications: fixture.notifications)
            let ledger = try await seedLedger(writer: fixture.controller.writer, appointments: orphan)
            let visibleBeforeRepair = try await CoreDataAppointmentRepository(writer: fixture.controller.writer)
                .appointments(localDates: [date])
            XCTAssertEqual(Set(visibleBeforeRepair.map(\.id)), Set((active + archived).map(\.id)))
            let ran = try await fixture.students.cleanupOrphanScheduling()
            XCTAssertTrue(ran)
            let completed = try await marker(writer: fixture.controller.writer)
            XCTAssertEqual(completed, "true")
            let pending = await fixture.notifications.scheduled
            let kept = active + archived
            XCTAssertEqual(
                Set(pending.keys), Set(kept.map { AppointmentNotificationIdentifier.make(appointmentID: $0.id) }))
            let rows = try await schedulingIDs(writer: fixture.controller.writer, entity: "AppointmentMO")
            let series = try await schedulingIDs(writer: fixture.controller.writer, entity: "RecurrenceSeriesMO")
            XCTAssertEqual(rows, Set(kept.map { $0.id.rawValue }))
            XCTAssertEqual(series, Set(kept.compactMap { $0.seriesID?.rawValue }))
            try await assertLedger(ledger, writer: fixture.controller.writer)

            let storeURL = fixture.controller.storeURL
            try await fixture.controller.shutdownForTesting()
            let reopened = try PersistenceController(storeURL: storeURL)
            let persistedRows = try await schedulingIDs(writer: reopened.writer, entity: "AppointmentMO")
            let persistedSeries = try await schedulingIDs(writer: reopened.writer, entity: "RecurrenceSeriesMO")
            XCTAssertEqual(persistedRows, Set(kept.map { $0.id.rawValue }))
            XCTAssertEqual(persistedSeries, Set(kept.compactMap { $0.seriesID?.rawValue }))
            try await assertLedger(ledger, writer: reopened.writer)
            let students = makeStudents(
                writer: reopened.writer, notifications: fixture.notifications, snapshots: fixture.snapshots)
            // A new synthetic orphan after marking proves the second launch
            // does not run the scheduling query/delete path again.
            let later = try await seedScheduling(
                studentID: orphanID, writer: reopened.writer, notifications: fixture.notifications)
            let ranAgain = try await students.cleanupOrphanScheduling()
            XCTAssertFalse(ranAgain)
            let retained = try await CoreDataAppointmentRepository(writer: reopened.writer).appointments(
                studentID: orphanID)
            XCTAssertEqual(Set(retained.map(\.id)), Set(later.map(\.id)))
            let refreshes = await fixture.snapshots.refreshCount
            XCTAssertEqual(refreshes, 1)
            try await reopened.shutdownForTesting()
        }

        func testCleanupSaveFailureRollsBackAndRemainsEligibleForRetryAfterRestart() async throws {
            let injector = TestFaultInjector()
            let fixture = try makeFixture(injector: injector)
            let orphan = try await seedScheduling(
                studentID: orphanID, writer: fixture.controller.writer, notifications: fixture.notifications)
            let pendingBefore = await fixture.notifications.scheduled
            injector.setFailure(at: .persistenceWriterSave, enabled: true)
            do {
                try await fixture.students.cleanupOrphanScheduling()
                XCTFail("Expected cleanup save failure")
            } catch FaultInjectionError.injected(.persistenceWriterSave) {}
            let pendingAfter = await fixture.notifications.scheduled
            XCTAssertEqual(pendingAfter, pendingBefore)
            let refreshes = await fixture.snapshots.refreshCount
            XCTAssertEqual(refreshes, 0)
            let storeURL = fixture.controller.storeURL
            try await fixture.controller.shutdownForTesting()
            let reopened = try PersistenceController(storeURL: storeURL)
            let completed = try await marker(writer: reopened.writer)
            let rows = try await schedulingIDs(writer: reopened.writer, entity: "AppointmentMO")
            let series = try await schedulingIDs(writer: reopened.writer, entity: "RecurrenceSeriesMO")
            XCTAssertNil(completed)
            XCTAssertEqual(rows, Set(orphan.map { $0.id.rawValue }))
            XCTAssertEqual(series, Set(orphan.compactMap { $0.seriesID?.rawValue }))
            let students = makeStudents(
                writer: reopened.writer, notifications: fixture.notifications, snapshots: fixture.snapshots)
            let retried = try await students.cleanupOrphanScheduling()
            XCTAssertTrue(retried)
            let remaining = try await schedulingIDs(writer: reopened.writer, entity: "AppointmentMO")
            let marked = try await marker(writer: reopened.writer)
            XCTAssertTrue(remaining.isEmpty)
            XCTAssertEqual(marked, "true")
            try await reopened.shutdownForTesting()
        }

        func testLaunchLifecycleCleansBeforeTodayAndCalendarReadScheduling() async throws {
            let directory = try TemporaryProtectedDirectory()
            let notifications = FakeNotificationScheduling()
            let snapshots = FakeWidgetSnapshotPublisher()
            let environment = try AppEnvironment(
                rootURL: directory.url, notificationCenter: notifications, widgetSnapshotPublisher: snapshots,
                sessionActivityController: NoopSessionActivityController())
            let writer = try XCTUnwrap(environment.persistenceWriter)
            try await seedStudent(studentID, writer: writer)
            let kept = try await seedScheduling(studentID: studentID, writer: writer, notifications: notifications)
            _ = try await seedScheduling(studentID: orphanID, writer: writer, notifications: notifications)
            let beforeRepair = try await CoreDataAppointmentRepository(writer: writer).appointments(localDates: [date])
            XCTAssertEqual(Set(beforeRepair.map(\.id)), Set(kept.map(\.id)))
            await AppLifecycleCoordinator().sceneDidBecomeActive(environment: environment)
            // Both Today and Calendar use this date-based repository query.
            let rows = try await CoreDataAppointmentRepository(writer: writer).appointments(localDates: [date])
            XCTAssertEqual(Set(rows.map(\.id)), Set(kept.map(\.id)))
            for row in rows {
                let student = try await CoreDataStudentRepository(writer: writer).student(id: row.studentID)
                XCTAssertFalse(student.displayName.value.isEmpty)
            }
            let completed = try await marker(writer: writer)
            XCTAssertEqual(completed, "true")
        }

        func testRestoreSuccessForcesCleanupDespiteBackupMarkerAndFailureDoesNotClean() async throws {
            let sourceRoot = try TemporaryProtectedDirectory()
            let source = try AppEnvironment(
                rootURL: sourceRoot.url, notificationCenter: FakeNotificationScheduling(),
                widgetSnapshotPublisher: FakeWidgetSnapshotPublisher(),
                sessionActivityController: NoopSessionActivityController())
            let sourceWriter = try XCTUnwrap(source.persistenceWriter)
            try await seedStudent(studentID, writer: sourceWriter, archived: true)
            let notifications = FakeNotificationScheduling()
            let kept = try await seedScheduling(
                studentID: studentID, writer: sourceWriter, notifications: notifications)
            let orphan = try await seedScheduling(
                studentID: orphanID, writer: sourceWriter, notifications: notifications)
            let ledger = try await seedLedger(writer: sourceWriter, appointments: orphan)
            try await CoreDataStudentRepository(writer: sourceWriter).markOrphanSchedulingCleanupCompleted()
            let exportDirectory = try TemporaryProtectedDirectory()
            let password = "合成备份口令甲乙丙丁"
            let exported = try await source.requireBackupCoordinator().exportInventory(
                BackupExportRequest(
                    password: BackupPassword(creating: password), destinationDirectory: exportDirectory.url))
            let destination = try TemporaryProtectedDirectory()
            let snapshots = FakeWidgetSnapshotPublisher()
            let environment = try AppEnvironment(
                rootURL: destination.url, notificationCenter: notifications, widgetSnapshotPublisher: snapshots,
                sessionActivityController: NoopSessionActivityController())
            let oldWriter = try XCTUnwrap(environment.persistenceWriter)
            let oldOrphan = try await seedScheduling(
                studentID: orphanID, writer: oldWriter, notifications: notifications)
            let viewModel = BackupRestoreFlowViewModel(coordinator: try environment.requireBackupCoordinator())
            viewModel.pickedFileURL = exported.fileURL
            viewModel.password = "合成错误口令戊己庚辛"
            let before = await notifications.scheduled
            await viewModel.restoreNow(using: environment)
            XCTAssertTrue(viewModel.failed)
            XCTAssertFalse(viewModel.succeeded)
            let unchanged = await notifications.scheduled
            XCTAssertEqual(unchanged, before)
            let failedRows = try await schedulingIDs(writer: oldWriter, entity: "AppointmentMO")
            let failedMarker = try await marker(writer: oldWriter)
            let failedRefreshes = await snapshots.refreshCount
            XCTAssertEqual(failedRows, Set(oldOrphan.map { $0.id.rawValue }))
            XCTAssertNil(failedMarker)
            XCTAssertEqual(failedRefreshes, 0)

            viewModel.password = password
            await viewModel.restoreNow(using: environment)
            XCTAssertTrue(viewModel.succeeded)
            XCTAssertFalse(viewModel.failed)
            let writer = try XCTUnwrap(environment.persistenceWriter)
            let restoredRows = try await schedulingIDs(writer: writer, entity: "AppointmentMO")
            let restoredSeries = try await schedulingIDs(writer: writer, entity: "RecurrenceSeriesMO")
            XCTAssertEqual(restoredRows, Set(kept.map { $0.id.rawValue }))
            XCTAssertEqual(restoredSeries, Set(kept.compactMap { $0.seriesID?.rawValue }))
            let pending = await notifications.scheduled
            for row in orphan { XCTAssertNil(pending[AppointmentNotificationIdentifier.make(appointmentID: row.id)]) }
            for row in kept { XCTAssertNotNil(pending[AppointmentNotificationIdentifier.make(appointmentID: row.id)]) }
            let completed = try await marker(writer: writer)
            let refreshed = await snapshots.refreshCount
            XCTAssertEqual(completed, "true")
            XCTAssertEqual(refreshed, 1)
            try await assertLedger(ledger, writer: writer)
            // Every restore runs repair even after the previous one marked it.
            viewModel.password = password
            await viewModel.restoreNow(using: environment)
            XCTAssertTrue(viewModel.succeeded)
            let secondWriter = try XCTUnwrap(environment.persistenceWriter)
            let secondRows = try await schedulingIDs(writer: secondWriter, entity: "AppointmentMO")
            let secondSeries = try await schedulingIDs(writer: secondWriter, entity: "RecurrenceSeriesMO")
            XCTAssertEqual(secondRows, Set(kept.map { $0.id.rawValue }))
            XCTAssertEqual(secondSeries, Set(kept.compactMap { $0.seriesID?.rawValue }))
        }
    }
#else
    import XCTest
    import FineCoach

    final class StudentPersistenceTests: XCTestCase {
        func testReleaseKeepsStudentDomainSurfaceWithoutFaultInjection() {
            XCTAssertEqual(StudentSex.female.rawValue, "female")
        }
    }
#endif

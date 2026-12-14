import XCTest

@testable import FineCoach

final class StudentDomainTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_700_000_000)
    private let firstID = StableUUID(UUID(uuidString: "11111111-1111-4111-8111-111111111111")!)
    private let secondID = StableUUID(UUID(uuidString: "22222222-2222-4222-8222-222222222222")!)

    func testBatchRowQueriesMatchIndividualQueries() async throws {
        let directory = try TemporaryProtectedDirectory()
        let controller = try PersistenceController(storeURL: directory.url.appendingPathComponent("batch.sqlite"))
        do {
            let repository = CoreDataAppointmentRepository(writer: controller.writer)
            var calendar = Calendar(identifier: .gregorian)
            calendar.timeZone = TimeZone(secondsFromGMT: 0)!
            let ids = (0..<6).map { _ in StableUUID(UUID()) }
            let date = LocalDate(date: now, calendar: calendar)
            for (student, day, status) in [
                (ids[0], 3, AppointmentStatus.scheduled), (ids[0], 1, .scheduled),
                (ids[0], 2, .cancelled), (ids[1], -1, .scheduled),
                (ids[1], 1, .cancelled), (ids[2], 2, .scheduled),
            ] {
                _ = try await repository.create(
                    Appointment(
                        id: StableUUID(UUID()), studentID: student, seriesID: nil,
                        date: date.addingDays(day, calendar: calendar), startTime: LocalTime(hour: 9, minute: 0),
                        status: status, trainingFocus: [.chest], createdAtUTC: now, updatedAtUTC: now))
            }
            let batch = try await repository.nextScheduledAppointments(studentIDs: ids, now: now, calendar: calendar)
            for id in ids {
                let original = try await repository.appointments(studentID: id)
                    .filter { $0.status == .scheduled && $0.startInstant(calendar: calendar) > now }
                    .min { $0.startInstant(calendar: calendar) < $1.startInstant(calendar: calendar) }
                XCTAssertEqual(batch[id], original)
            }
            XCTAssertEqual(batch.count, 2)
            XCTAssertEqual(batch[ids[0]]?.date, date.addingDays(1, calendar: calendar))
            let packages = CoreDataCoursePackageRepository(writer: controller.writer)
            let credits = CreditLedgerUseCases(
                repository: packages, clock: TestClock(utcDate: now),
                ids: TestIDGenerator(ids: (0..<20).map { _ in UUID() }))
            for id in ids.prefix(4) {
                let package = try await credits.createActivePackage(
                    studentID: id, observedActivePackageID: nil, name: nil,
                    totalCredits: id == ids[3] ? 1 : 10, startDate: nil, endDate: nil)
                if id == ids[0] || id == ids[3] {
                    _ = try await credits.debitOnSessionComplete(packageID: package.id, sessionID: StableUUID(UUID()))
                } else if id == ids[2] {
                    _ = try await credits.endPackage(packageID: package.id)
                }
            }
            let balances = try await credits.activePackageBalances(studentIDs: ids)
            for id in ids {
                let package = try await credits.activePackage(studentID: id)
                if let package {
                    let original = try await credits.balance(packageID: package.id)
                    XCTAssertEqual(balances[id], original)
                } else {
                    XCTAssertNil(balances[id])
                }
            }
            XCTAssertEqual(balances[ids[0]], 9)
            XCTAssertEqual(balances[ids[1]], 10)
            XCTAssertNil(balances[ids[2]])
            XCTAssertEqual(balances[ids[3]], 0)
            let emptyAppointments = try await repository.nextScheduledAppointments(
                studentIDs: [], now: now, calendar: calendar)
            let emptyBalances = try await credits.activePackageBalances(studentIDs: [])
            XCTAssertTrue(emptyAppointments.isEmpty)
            XCTAssertTrue(emptyBalances.isEmpty)
            try await controller.shutdownForTesting()
        } catch {
            try? await controller.shutdownForTesting()
            throw error
        }
    }

    func testRequiredFieldsRejectEmptyDisplayNameAndMissingSex() {
        XCTAssertThrowsError(
            try StudentDraft(displayName: "   ", sex: .female).makeStudent(id: firstID, now: now)
        ) { error in
            XCTAssertEqual(error as? DomainError, .emptyText)
        }

        XCTAssertThrowsError(
            try StudentDraft(displayName: "林青").makeStudent(id: firstID, now: now)
        ) { error in
            XCTAssertEqual(error as? DomainError, .invalidState)
        }
    }

    func testOptionalFieldsPersistWhenFilledAndClearWhenBlank() throws {
        let filled = try StudentDraft(
            displayName: " 林青 ",
            sex: .female,
            trainingGoal: " 提升基础力量 ",
            injuryNotes: " 合成测试备注：保持动作节奏。 ",
            privateCoachNote: " 晚班 ",
            phone: " 13800001111 ",
            wechatID: " linqing_test "
        ).makeStudent(id: firstID, now: now)

        XCTAssertEqual(filled.displayName.value, "林青")
        XCTAssertEqual(filled.sex, .female)
        XCTAssertEqual(filled.trainingGoal?.value, "提升基础力量")
        XCTAssertEqual(filled.injuryNotes?.value, "合成测试备注：保持动作节奏。")
        XCTAssertEqual(filled.privateCoachNote?.value, "晚班")
        XCTAssertEqual(filled.phone?.value, "13800001111")
        XCTAssertEqual(filled.wechatID?.value, "linqing_test")
        XCTAssertEqual(filled.lifecycle, .active)

        let cleared = try filled.updating(
            from: StudentDraft(displayName: "林青", sex: .undisclosed),
            now: now.addingTimeInterval(60)
        )
        XCTAssertEqual(cleared.id, filled.id)
        XCTAssertEqual(cleared.sex, .undisclosed)
        XCTAssertNil(cleared.trainingGoal)
        XCTAssertNil(cleared.injuryNotes)
        XCTAssertNil(cleared.privateCoachNote)
        XCTAssertNil(cleared.phone)
        XCTAssertNil(cleared.wechatID)
        XCTAssertEqual(cleared.createdAtUTC, filled.createdAtUTC)
        XCTAssertEqual(cleared.updatedAtUTC, now.addingTimeInterval(60))
    }

    func testSameDisplayNameCanCoexistWithStableDistinctIDs() throws {
        let first = try StudentDraft(displayName: "林林", sex: .other, privateCoachNote: "工作室午班")
            .makeStudent(id: firstID, now: now)
        let second = try StudentDraft(displayName: "林林", sex: .female, privateCoachNote: "晚间私教")
            .makeStudent(id: secondID, now: now)

        XCTAssertEqual(first.displayName, second.displayName)
        XCTAssertNotEqual(first.id, second.id)

        let renamed = try first.updating(
            from: StudentDraft(displayName: "小林", sex: .other, privateCoachNote: "工作室午班"),
            now: now.addingTimeInterval(10)
        )
        XCTAssertEqual(renamed.id, first.id)
        XCTAssertEqual(renamed.displayName.value, "小林")
    }

    func testTextOverUTF8CeilingIsRejectedBeforeSave() {
        let oversized = String(repeating: "测", count: (64 * 1024) + 1)
        XCTAssertThrowsError(
            try StudentDraft(displayName: oversized, sex: .male).makeStudent(id: firstID, now: now)
        ) { error in
            XCTAssertEqual(error as? DomainError, .textTooLong(maximumBytes: ValidatedText.maximumUTF8Bytes))
        }
        XCTAssertThrowsError(
            try StudentDraft(displayName: "林青", sex: .male, injuryNotes: oversized)
                .makeStudent(id: firstID, now: now)
        ) { error in
            XCTAssertEqual(error as? DomainError, .textTooLong(maximumBytes: ValidatedText.maximumUTF8Bytes))
        }
    }

    func testAllSexCasesAreAccepted() throws {
        for sex in StudentSex.allCases {
            let student = try StudentDraft(displayName: "周宁", sex: sex).makeStudent(id: firstID, now: now)
            XCTAssertEqual(student.sex, sex)
        }
        XCTAssertEqual(StudentSex.allCases.map(\.rawValue), ["male", "female", "other", "undisclosed"])
    }

    func testArchiveRestoreAndIllegalTransitions() throws {
        let active = try StudentDraft(displayName: "周宁", sex: .male).makeStudent(id: firstID, now: now)
        XCTAssertTrue(active.canStartSession())

        let archived = try active.archived(now: now.addingTimeInterval(5))
        XCTAssertEqual(archived.lifecycle, .archived)
        XCTAssertFalse(archived.canStartSession())
        XCTAssertEqual(archived.id, active.id)

        XCTAssertThrowsError(try archived.archived(now: now)) { error in
            XCTAssertEqual(error as? DomainError, .invalidState)
        }

        let restored = try archived.restored(now: now.addingTimeInterval(10))
        XCTAssertEqual(restored.lifecycle, .active)
        XCTAssertTrue(restored.canStartSession())

        XCTAssertThrowsError(try active.restored(now: now)) { error in
            XCTAssertEqual(error as? DomainError, .invalidState)
        }
    }

    func testDeletionRequiresMatchingDisplayNameAndNoInProgressSession() throws {
        let student = try StudentDraft(displayName: "林青", sex: .female).makeStudent(id: firstID, now: now)

        XCTAssertThrowsError(
            try StudentDeletionPolicy.ensureCanDelete(hasInProgressSession: true)
        ) { error in
            XCTAssertEqual(error as? DomainError, .invalidState)
        }
        XCTAssertNoThrow(try StudentDeletionPolicy.ensureCanDelete(hasInProgressSession: false))

        XCTAssertThrowsError(
            try StudentDeletionPolicy.confirmDisplayName(expected: student.displayName, typed: "林 青")
        ) { error in
            XCTAssertEqual(error as? DomainError, .invalidState)
        }
        XCTAssertThrowsError(
            try StudentDeletionPolicy.confirmDisplayName(expected: student.displayName, typed: "")
        ) { error in
            XCTAssertEqual(error as? DomainError, .invalidState)
        }
        XCTAssertNoThrow(
            try StudentDeletionPolicy.confirmDisplayName(expected: student.displayName, typed: " 林青 ")
        )
    }

    func testNFCNormalizationDoesNotChangeStableIdentity() throws {
        let composed = try StudentDraft(displayName: "林青", sex: .female).makeStudent(id: firstID, now: now)
        let decomposed = try composed.updating(
            from: StudentDraft(displayName: "林青".decomposedStringWithCanonicalMapping, sex: .female),
            now: now.addingTimeInterval(1)
        )
        XCTAssertEqual(composed.id, decomposed.id)
        XCTAssertEqual(composed.displayName, decomposed.displayName)
        XCTAssertEqual(decomposed.displayName.value, decomposed.displayName.value.precomposedStringWithCanonicalMapping)
    }
}

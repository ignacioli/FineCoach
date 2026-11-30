import Foundation
import os

// DEBUG-only seed for the human review of the M2 export screens (tasks T038) and an M1 UI
// regression walkthrough (several fictional students, packages, appointments, templates). All
// data is fictional. Launch with `-FineCoachSeedArchiveExport` (add `-FineCoachResetStore` to start from
// an empty store; an existing non-empty store is left untouched). Not compiled into Release.
#if DEBUG
    enum ArchiveExportDebugSeed {
        static let launchArgument = "-FineCoachSeedArchiveExport"
        static let insightsLaunchArgument = "-FineCoachSeedInsightsDemo"

        static var insightsRequested: Bool {
            ProcessInfo.processInfo.arguments.contains(insightsLaunchArgument)
        }

        /// Appends fictional Stage E fixtures without resetting or editing existing records.
        @MainActor
        @discardableResult
        static func seedInsightsDemo(in environment: AppEnvironment) async -> Bool {
            defer { setDaysAgo(0) }
            guard let students = environment.studentUseCases,
                let sessions = environment.sessionUseCases,
                let exercises = environment.exerciseUseCases,
                let appointments = environment.appointmentUseCases,
                let credits = environment.creditLedgerUseCases
            else { return false }
            do {
                if try await students.searchActive(query: "吴停滞").contains(where: { $0.displayName.value == "吴停滞" }) {
                    return true
                }
                try await exercises.seedIfNeeded()
                try await students.completeOnboarding()
                let calendar = Calendar.current
                let today = appointments.todayLocalDate()
                let stagnant = try await students.create(
                    draft: StudentDraft(displayName: "吴停滞", sex: .undisclosed))
                _ = try await credits.createActivePackage(
                    studentID: stagnant.id, observedActivePackageID: nil, name: nil, totalCredits: 20, startDate: nil,
                    endDate: nil)
                for (index, days) in [40, 33, 20, 13, 6].enumerated() {
                    setDaysAgo(days)
                    let active = try await sessions.startOrOpen(studentID: stagnant.id)
                    let squat = try await sessions.addCatalogExercise(sessionID: active.id, itemID: squatID)
                    try await recordSets(squat, base: [60, 60, 56, 58, 60][index], using: sessions)
                    let bench = try await sessions.addCatalogExercise(sessionID: active.id, itemID: benchID)
                    try await recordSets(bench, base: 30 + index * 5, using: sessions)
                    _ = try await sessions.finish(sessionID: active.id)
                }
                setDaysAgo(0)
                let low = try await students.create(
                    draft: StudentDraft(displayName: "郑快用完", sex: .undisclosed))
                _ = try await credits.createActivePackage(
                    studentID: low.id, observedActivePackageID: nil, name: nil, totalCredits: 1, startDate: nil,
                    endDate: nil)
                let expiring = try await students.create(
                    draft: StudentDraft(displayName: "钱快到期", sex: .undisclosed))
                _ = try await credits.createActivePackage(
                    studentID: expiring.id, observedActivePackageID: nil, name: nil, totalCredits: 8, startDate: nil,
                    endDate: today.addingDays(3, calendar: calendar))
                let exhausted = try await students.create(
                    draft: StudentDraft(displayName: "林已用完", sex: .undisclosed))
                let package = try await credits.createActivePackage(
                    studentID: exhausted.id, observedActivePackageID: nil, name: nil, totalCredits: 1, startDate: nil,
                    endDate: nil)
                setDaysAgo(1)
                let appointment = try await appointments.createSingle(
                    studentID: exhausted.id, date: today.addingDays(-1, calendar: calendar),
                    startTime: LocalTime(hour: 8, minute: 0), reminderEnabled: false,
                    reminderLeadMinutes: nil, overrideConflict: true)
                _ = try await appointments.startTraining(appointmentID: appointment.id)
                let completed = try await trainedSession(
                    studentID: exhausted.id, exercises: [squatID], base: 20, using: sessions)
                _ = try await appointments.completeSession(appointmentID: appointment.id)
                try await credits.debitOnSessionComplete(packageID: package.id, sessionID: completed.id)
                setDaysAgo(0)
                for (index, student) in [stagnant, low, expiring, exhausted].enumerated() {
                    _ = try await appointments.createSingle(
                        studentID: student.id, date: today.addingDays(2, calendar: calendar),
                        startTime: LocalTime(hour: 8 + index, minute: 0), reminderEnabled: false,
                        reminderLeadMinutes: nil, overrideConflict: true)
                }
                let inactive = try await students.create(
                    draft: StudentDraft(displayName: "冯很久没来", sex: .undisclosed))
                setDaysAgo(20)
                _ = try await trainedSession(
                    studentID: inactive.id, exercises: [benchID], base: 20, using: sessions)
                return true
            } catch {
                return false
            }
        }

        /// Seconds the seed clock runs behind real time while sessions are being recorded, so the
        /// completed sessions land on different days. Zero outside seeding.
        private static let offsetSeconds = OSAllocatedUnfairLock(initialState: 0.0)
        private static let attendanceSeedDate = OSAllocatedUnfairLock<Date?>(initialState: nil)

        static var isRequested: Bool {
            ProcessInfo.processInfo.arguments.contains(launchArgument)
        }

        static func makeClock() -> SystemClock {
            SystemClock(wallClock: {
                attendanceSeedDate.withLock { $0 } ?? Date().addingTimeInterval(-offsetSeconds.withLock { $0 })
            })
        }

        private static func setDaysAgo(_ days: Int) {
            offsetSeconds.withLock { $0 = Double(days) * 86_400 }
        }

        private static let benchID = StableExerciseID(rawValue: "3717d144-7815-4a97-9a56-956fb889c996")!
        private static let squatID = StableExerciseID(rawValue: "a2f5b6ef-b780-49c0-8d96-fdaff23e27ce")!
        private static let inclineID = StableExerciseID(rawValue: "275fb49f-975c-4d6e-9d63-2c86ed740f40")!

        /// Seeds the review roster: 王小明 (M2-02 export review fixture: one student with a display
        /// name, sex, six completed sessions, three summaries, body metrics) plus the M1 walkthrough
        /// students listed in `seedMoreStudents`. Injury note, coach private note and contact
        /// fields are filled in so the reviewer can see they are absent from the export.
        /// Returns `false` when seeding stopped early; an existing non-empty store counts as done.
        @MainActor
        @discardableResult
        static func seed(in environment: AppEnvironment) async -> Bool {
            guard let students = environment.studentUseCases,
                let sessions = environment.sessionUseCases,
                let exercises = environment.exerciseUseCases,
                let history = environment.historyUseCases,
                let body = environment.bodyDataUseCases,
                let appointments = environment.appointmentUseCases,
                let credits = environment.creditLedgerUseCases,
                let templates = environment.templateUseCases
            else {
                return false
            }
            defer { setDaysAgo(0) }
            do {
                if try await !students.searchActive(query: "").isEmpty {
                    try await students.completeOnboarding()
                    return true
                }
                try await students.completeOnboarding()
                try await exercises.seedIfNeeded()
                try await seedReviewStudent(students: students, sessions: sessions, history: history, body: body)
                try await seedMoreStudents(
                    students: students, sessions: sessions, history: history, body: body,
                    appointments: appointments, credits: credits, templates: templates)
                try await seedAttendanceStudent(students: students, sessions: sessions)
                // A leftover in-progress training would block every other flow.
                return try await students.inProgressTraining() == nil
            } catch {
                return false
            }
        }

        @MainActor
        private static func seedReviewStudent(
            students: StudentUseCases,
            sessions: ActiveSessionUseCases,
            history: HistoryUseCases,
            body: BodyDataUseCases
        ) async throws {
            let student = try await students.create(
                draft: StudentDraft(
                    displayName: "王小明",
                    sex: .male,
                    trainingGoal: "合成测试目标：增肌",
                    injuryNotes: "合成测试备注：左膝旧伤，避免深蹲过低。",
                    privateCoachNote: "合成测试备注：偏好电话沟通。",
                    phone: "13800138000",
                    wechatID: "synthetic_wechat"
                )
            )

            // (days ago, catalog exercises, extra exercise, summary)
            let plan: [(Int, [StableExerciseID], Extra?, String?)] = [
                (35, [benchID, squatID], nil, nil),
                (28, [benchID, inclineID], .custom("弹力带侧走"), "今天深蹲感觉膝盖比上周稳，最后一组有点吃力。"),
                (21, [squatID, benchID], .oneOff("手腕灵活性练习"), nil),
                (14, [benchID, squatID], nil, "睡得不太好，热身多做了五分钟。"),
                (7, [inclineID, benchID], .oneOff("平衡垫单腿站"), nil),
                (1, [benchID, squatID], nil, "第一次做到 90kg × 8，很开心！"),
            ]
            for (index, entry) in plan.enumerated() {
                setDaysAgo(entry.0)
                let active = try await sessions.startOrOpen(studentID: student.id)
                for catalogID in entry.1 {
                    let session = try await sessions.addCatalogExercise(
                        sessionID: active.id,
                        itemID: catalogID
                    )
                    try await recordSets(session, base: 50 + index * 5, using: sessions)
                }
                switch entry.2 {
                case .custom(let name):
                    let session = try await sessions.addCustomToLibraryAndSession(
                        sessionID: active.id,
                        name: name,
                        recordMode: .weightReps
                    )
                    try await recordSets(session, base: 10, using: sessions)
                case .oneOff(let name):
                    let session = try await sessions.addSessionOnlyExercise(
                        sessionID: active.id,
                        displayName: name,
                        recordMode: .weightReps
                    )
                    try await recordSets(session, base: 16, using: sessions)
                case nil:
                    break
                }
                let finished = try await sessions.finish(sessionID: active.id)
                _ = try await history.saveSummaryNotes(
                    sessionID: finished.id,
                    trainingFocus: [.chest, .thighs],
                    privateCoachNote: "合成测试备注：教练私有记录。",
                    studentFacingSummary: entry.3 ?? ""
                )
            }
            setDaysAgo(0)

            let shoulder = try await body.createCustomMetric(studentID: student.id, name: "肩宽", unit: "cm")
            let now = Date()
            func day(_ days: Int) -> Date { now.addingTimeInterval(-Double(days) * 86_400) }
            for (days, value) in [(30, "70.5"), (15, "69.8"), (2, "69.2")] {
                try await body.recordMeasurement(
                    studentID: student.id, metricID: BuiltInBodyMetric.weight.id,
                    value: value, enteredUnit: "kg", at: day(days))
            }
            for (days, value) in [(30, "18.5"), (2, "17.9")] {
                try await body.recordMeasurement(
                    studentID: student.id, metricID: BuiltInBodyMetric.bodyFatPercent.id,
                    value: value, enteredUnit: "%", at: day(days))
            }
            for (days, value) in [(30, "44"), (2, "44.5")] {
                try await body.recordMeasurement(
                    studentID: student.id, metricID: shoulder.id,
                    value: value, enteredUnit: "cm", at: day(days))
            }
        }

        // MARK: M1 walkthrough roster

        /// Fictional students for the M1 UI regression walkthrough. Names, phones (13800138xxx
        /// placeholders) and WeChat IDs are synthetic. Only catalog exercises are used here: custom
        /// and one-off exercise names share one global namespace with the catalog, and a collision
        /// aborts the whole seed.
        ///
        /// - 李思远: active 10-credit package (5 used: 4 past sessions + today's completed
        ///   appointment), weekly series of 6 starting today 18:00.
        /// - 陈嘉怡: 3-credit package fully used (balance 0 -> low-balance alert), absent today
        ///   09:00 (not charged), one scheduled appointment in 2 days.
        /// - 欧阳慕容雪莉安娜·德拉克鲁瓦-史密斯（长名字换行测试）: sex 其他, expired package
        ///   (end date in the past), cancelled-with-reason appointment today 11:00.
        /// - 张浩然: no package, four sessions with summaries, body measurements, scheduled today
        ///   13:00 plus an every-two-days series from tomorrow; source of one saved template.
        /// - 赵无数: sex undisclosed, no other data (empty states), scheduled today 15:30.
        /// - 周十节: stage D milestone demo. Nine completed sessions (weights rising 40 kg -> 56 kg,
        ///   63 to 7 days ago), so the walkthrough appointment today 16:30 is the 10th completed
        ///   session and shows the 「第 10 节课」milestone on the summary and share card.
        /// - 孙已归档: two sessions, then archived.
        /// - Templates: 「推日·胸肩」 (saved from 张浩然's last session) and 「腿日基础」 (blank + exercises).
        @MainActor
        private static func seedMoreStudents(
            students: StudentUseCases,
            sessions: ActiveSessionUseCases,
            history: HistoryUseCases,
            body: BodyDataUseCases,
            appointments: AppointmentUseCases,
            credits: CreditLedgerUseCases,
            templates: TemplateUseCases
        ) async throws {
            let calendar = Calendar.current
            let today = appointments.todayLocalDate()
            func at(_ hour: Int, _ minute: Int = 0) throws -> LocalTime { try LocalTime(hour: hour, minute: minute) }

            // 李思远
            let siyuan = try await students.create(
                draft: StudentDraft(
                    displayName: "李思远", sex: .male, trainingGoal: "合成测试目标：减脂塑形",
                    injuryNotes: "", privateCoachNote: "合成测试备注：喜欢早上训练。",
                    phone: "13800138001", wechatID: "synthetic_lisiyuan"))
            let siyuanPackage = try await credits.createActivePackage(
                studentID: siyuan.id, observedActivePackageID: nil, name: "私教 10 次卡", totalCredits: 10,
                startDate: today.addingDays(-30, calendar: calendar),
                endDate: today.addingDays(60, calendar: calendar))
            for (index, days) in [24, 17, 10, 3].enumerated() {
                setDaysAgo(days)
                let finished = try await trainedSession(
                    studentID: siyuan.id, exercises: [squatID, benchID], base: 40 + index * 5, using: sessions)
                try await credits.debitOnSessionComplete(packageID: siyuanPackage.id, sessionID: finished.id)
            }
            setDaysAgo(0)
            // Today 07:00, completed through the real appointment -> training flow.
            let completedToday = try await appointments.createSingle(
                studentID: siyuan.id, date: today, startTime: try at(7), reminderEnabled: false,
                reminderLeadMinutes: nil, trainingFocus: [.thighs, .chest], overrideConflict: false)
            _ = try await appointments.startTraining(appointmentID: completedToday.id)
            let completedSession = try await trainedSession(
                studentID: siyuan.id, exercises: [squatID, inclineID], base: 60, using: sessions)
            _ = try await appointments.completeSession(appointmentID: completedToday.id)
            try await credits.debitOnSessionComplete(packageID: siyuanPackage.id, sessionID: completedSession.id)
            _ = try await appointments.createRecurring(
                studentID: siyuan.id,
                draft: RecurringAppointmentDraft(
                    intervalDays: .everyWeek, termination: .repeatCount(6), firstOccurrenceDate: today,
                    startTime: try at(18), trainingFocus: [.thighs, .glutes]),
                overrideConflict: false)

            // 陈嘉怡
            let jiayi = try await students.create(
                draft: StudentDraft(
                    displayName: "陈嘉怡", sex: .female, trainingGoal: "合成测试目标：体态改善",
                    phone: "13800138002", wechatID: "synthetic_chenjiayi"))
            let jiayiPackage = try await credits.createActivePackage(
                studentID: jiayi.id, observedActivePackageID: nil, name: "体验 3 次卡", totalCredits: 3,
                startDate: today.addingDays(-20, calendar: calendar),
                endDate: today.addingDays(30, calendar: calendar))
            for days in [14, 8, 2] {
                setDaysAgo(days)
                let finished = try await trainedSession(
                    studentID: jiayi.id, exercises: [inclineID], base: 20, using: sessions)
                try await credits.debitOnSessionComplete(packageID: jiayiPackage.id, sessionID: finished.id)
            }
            setDaysAgo(0)
            let absent = try await appointments.createSingle(
                studentID: jiayi.id, date: today, startTime: try at(9), reminderEnabled: false,
                reminderLeadMinutes: nil, overrideConflict: false)
            _ = try await appointments.markAbsent(appointmentID: absent.id, creditChoice: .notCharged)
            _ = try await appointments.createSingle(
                studentID: jiayi.id, date: today.addingDays(2, calendar: calendar), startTime: try at(15),
                trainingFocus: [.back], overrideConflict: false)

            // Long display name + expired package
            let longName = try await students.create(
                draft: StudentDraft(
                    displayName: "欧阳慕容雪莉安娜·德拉克鲁瓦-史密斯（长名字换行测试）", sex: .other,
                    trainingGoal: "合成测试目标：一个很长很长很长很长很长很长很长很长很长的训练目标描述，用来检查多行换行。",
                    phone: "13800138003", wechatID: "synthetic_long_name"))
            let longPackage = try await credits.createActivePackage(
                studentID: longName.id, observedActivePackageID: nil, name: "已过期的五次卡", totalCredits: 5,
                startDate: today.addingDays(-60, calendar: calendar),
                endDate: today.addingDays(-3, calendar: calendar))
            setDaysAgo(40)
            let longSession = try await trainedSession(
                studentID: longName.id, exercises: [benchID], base: 30, using: sessions)
            try await credits.debitOnSessionComplete(packageID: longPackage.id, sessionID: longSession.id)
            setDaysAgo(0)
            let cancelled = try await appointments.createSingle(
                studentID: longName.id, date: today, startTime: try at(11), reminderEnabled: false,
                reminderLeadMinutes: nil, overrideConflict: false)
            _ = try await appointments.cancel(appointmentID: cancelled.id, reason: "合成测试：学员临时有事")

            // 张浩然: sessions, summaries, body data, appointments, template source
            let haoran = try await students.create(
                draft: StudentDraft(
                    displayName: "张浩然", sex: .male, trainingGoal: "合成测试目标：增肌增重",
                    injuryNotes: "合成测试备注：右肩轻微不适。", phone: "13800138004",
                    wechatID: "synthetic_zhanghaoran"))
            var lastHaoranSession: Session?
            for (index, days) in [20, 13, 6, 2].enumerated() {
                setDaysAgo(days)
                let finished = try await trainedSession(
                    studentID: haoran.id, exercises: [benchID, inclineID, squatID], base: 55 + index * 5,
                    using: sessions)
                _ = try await history.saveSummaryNotes(
                    sessionID: finished.id, trainingFocus: [.chest, .shoulders],
                    privateCoachNote: "合成测试备注：教练私有记录。",
                    studentFacingSummary: index % 2 == 0 ? "" : "合成测试总结：本周重量稳步提升。")
                lastHaoranSession = finished
            }
            setDaysAgo(0)
            let now = Date()
            func day(_ days: Int) -> Date { now.addingTimeInterval(-Double(days) * 86_400) }
            let measurements: [(BuiltInBodyMetric, String, [(Int, String)])] = [
                (.weight, "kg", [(28, "72.0"), (20, "72.8"), (13, "73.4"), (6, "73.9"), (1, "74.5")]),
                (.bodyFatPercent, "%", [(28, "16.2"), (13, "15.8"), (1, "15.1")]),
                (.waist, "cm", [(28, "80"), (1, "79")]),
                (.height, "cm", [(28, "178")]),
            ]
            for (metric, unit, points) in measurements {
                for (days, value) in points {
                    try await body.recordMeasurement(
                        studentID: haoran.id, metricID: metric.id, value: value, enteredUnit: unit, at: day(days))
                }
            }
            _ = try await appointments.createSingle(
                studentID: haoran.id, date: today, startTime: try at(13), trainingFocus: [.chest],
                overrideConflict: false)
            _ = try await appointments.createRecurring(
                studentID: haoran.id,
                draft: RecurringAppointmentDraft(
                    intervalDays: .everyTwoDays, termination: .repeatCount(4),
                    firstOccurrenceDate: today.addingDays(1, calendar: calendar), startTime: try at(10),
                    trainingFocus: [.back, .arms]),
                overrideConflict: false)
            if let lastHaoranSession {
                let sections = try await templates.sessionSections(sessionID: lastHaoranSession.id)
                try await templates.saveAsTemplate(
                    from: lastHaoranSession, existingSessionSections: sections, name: "推日·胸肩",
                    trainingFocus: [.chest, .shoulders])
            }
            let legDay = try await templates.createBlankTemplate(name: "腿日基础", trainingFocus: [.thighs, .glutes])
            try await templates.addExercise(templateID: legDay.id, displayName: "杠铃深蹲", recordMode: .weightReps)
            try await templates.addExercise(templateID: legDay.id, displayName: "罗马尼亚硬拉", recordMode: .weightReps)

            // 赵无数: almost no data
            let empty = try await students.create(
                draft: StudentDraft(displayName: "赵无数", sex: .undisclosed))
            _ = try await appointments.createSingle(
                studentID: empty.id, date: today, startTime: try at(15, 30), overrideConflict: false)

            // 周十节: the stage D milestone demo. Nine completed sessions so that starting today's
            // 16:30 appointment during the walkthrough finishes the 10th.
            let milestone = try await students.create(
                draft: StudentDraft(
                    displayName: "周十节", sex: .female,
                    trainingGoal: "合成测试目标：第 10 节课里程碑演示",
                    phone: "13800138007", wechatID: "synthetic_zhoushijie"))
            for (index, days) in [63, 56, 49, 42, 35, 28, 21, 14, 7].enumerated() {
                setDaysAgo(days)
                _ = try await trainedSession(
                    studentID: milestone.id, exercises: [squatID, benchID], base: 40 + index * 2,
                    using: sessions)
            }
            setDaysAgo(0)
            _ = try await appointments.createSingle(
                studentID: milestone.id, date: today, startTime: try at(16, 30), reminderEnabled: false,
                reminderLeadMinutes: nil, trainingFocus: [.thighs, .chest], overrideConflict: false)

            // 孙已归档
            let archived = try await students.create(
                draft: StudentDraft(
                    displayName: "孙已归档", sex: .female, trainingGoal: "合成测试目标：已停课",
                    phone: "13800138005", wechatID: "synthetic_sun_archived"))
            for days in [50, 45] {
                setDaysAgo(days)
                _ = try await trainedSession(
                    studentID: archived.id, exercises: [squatID], base: 35, using: sessions)
            }
            setDaysAgo(0)
            _ = try await students.archive(id: archived.id)
        }

        @MainActor
        private static func seedAttendanceStudent(students: StudentUseCases, sessions: ActiveSessionUseCases)
            async throws
        {
            defer { attendanceSeedDate.withLock { $0 = nil } }
            let student = try await students.create(
                draft: StudentDraft(displayName: "林小禾", sex: .undisclosed))
            var calendar = Calendar(identifier: .gregorian)
            calendar.timeZone = .current
            calendar.firstWeekday = 2
            guard let currentWeek = calendar.dateInterval(of: .weekOfYear, for: Date())?.start else {
                throw DomainError.invalidState
            }
            for week in 0..<8 {
                guard let start = calendar.date(byAdding: .weekOfYear, value: week - 8, to: currentWeek),
                    let nextWeek = calendar.date(byAdding: .weekOfYear, value: 1, to: start),
                    let first = calendar.date(byAdding: .hour, value: 12, to: start)
                else { throw DomainError.invalidState }
                // Pin the clock so persistence work cannot move the Sunday session into Monday.
                for (index, date) in [first, nextWeek.addingTimeInterval(-0.001)].enumerated() {
                    attendanceSeedDate.withLock { $0 = date }
                    _ = try await trainedSession(
                        studentID: student.id, exercises: [squatID], base: 30 + (week * 2 + index) * 2,
                        using: sessions)
                }
            }
        }

        /// Starts (or reopens) the active session, records three confirmed sets per catalog
        /// exercise, finishes it, and returns the completed session.
        @MainActor
        private static func trainedSession(
            studentID: StableUUID,
            exercises: [StableExerciseID],
            base: Int,
            using sessions: ActiveSessionUseCases
        ) async throws -> Session {
            let active = try await sessions.startOrOpen(studentID: studentID)
            for catalogID in exercises {
                let session = try await sessions.addCatalogExercise(
                    sessionID: active.id,
                    itemID: catalogID
                )
                try await recordSets(session, base: base, using: sessions)
            }
            return try await sessions.finish(sessionID: active.id)
        }

        private enum Extra {
            case custom(String)
            case oneOff(String)
        }

        @MainActor
        private static func recordSets(_ session: Session, base: Int, using sessions: ActiveSessionUseCases)
            async throws
        {
            guard let exerciseID = session.exercises.last?.id else {
                return
            }
            for offset in 0..<3 {
                let added = try await sessions.addSet(
                    sessionID: session.id,
                    exerciseID: exerciseID,
                    input: TrainingSetInput(
                        recordMode: .weightReps,
                        weightValue: String(base + offset * 2),
                        repetitionCount: "8",
                        unit: .kilograms
                    )
                )
                if let setID = added.exercises.last?.sets.last?.id {
                    _ = try await sessions.confirmSet(sessionID: session.id, setID: setID)
                }
            }
        }
    }

    // MARK: App Store screenshot roster

    /// DEBUG-only fictional roster used to capture the App Store screenshots. Launch with
    /// `-FineCoachResetStore -FineCoachSeedStoreShots`. It lives in this file so it can reuse the
    /// private seed clock and helpers. Today's classes start at 10:00 or later, so capture while the
    /// device clock is earlier than that, otherwise Today shows them as overdue. All names are
    /// synthetic. Not compiled into Release.
    extension ArchiveExportDebugSeed {
        static let storeShotsLaunchArgument = "-FineCoachSeedStoreShots"

        static var storeShotsRequested: Bool {
            ProcessInfo.processInfo.arguments.contains(storeShotsLaunchArgument)
        }

        private static let deadliftID = StableExerciseID(rawValue: "ee8e8db4-2d82-49e1-ab7f-891e9a354934")!
        private static let overheadID = StableExerciseID(rawValue: "8b0a0371-c0a9-42a7-aab7-68d520542fb2")!
        private static let pulldownID = StableExerciseID(rawValue: "55b9d286-c4cc-4a29-97ad-58cb13c2bb7e")!
        private static let rowID = StableExerciseID(rawValue: "4af6dbd9-8991-484b-9810-68f117c21edf")!
        private static let legPressID = StableExerciseID(rawValue: "66a42396-c207-44da-bc75-758a89d32404")!
        private static let romanianID = StableExerciseID(rawValue: "2e7ffff9-e603-4b28-98c8-31d1a6ce8cd9")!

        @MainActor
        @discardableResult
        static func seedStoreShots(in environment: AppEnvironment) async -> Bool {
            guard let students = environment.studentUseCases,
                let sessions = environment.sessionUseCases,
                let exercises = environment.exerciseUseCases,
                let body = environment.bodyDataUseCases,
                let appointments = environment.appointmentUseCases,
                let credits = environment.creditLedgerUseCases
            else { return false }
            defer { setDaysAgo(0) }
            do {
                if try await !students.searchActive(query: "").isEmpty {
                    try await students.completeOnboarding()
                    return true
                }
                try await students.completeOnboarding()
                try await exercises.seedIfNeeded()
                let calendar = Calendar.current
                let today = appointments.todayLocalDate()

                // (exercise, base weight in kg) per session; weights climb each week.
                func session(
                    _ student: StableUUID, daysAgo: Int, _ plan: [(StableExerciseID, Int)]
                ) async throws -> Session {
                    setDaysAgo(daysAgo)
                    let active = try await sessions.startOrOpen(studentID: student)
                    for (exerciseID, base) in plan {
                        let updated = try await sessions.addCatalogExercise(
                            sessionID: active.id, itemID: exerciseID)
                        try await recordSets(updated, base: base, using: sessions)
                    }
                    return try await sessions.finish(sessionID: active.id)
                }

                // 林晓峰: twelve weekly sessions, the last four booked and charged against a package.
                let main = try await students.create(
                    draft: StudentDraft(displayName: "林晓峰", sex: .male, trainingGoal: "增肌，力量提升"))
                let mainPackage = try await credits.createActivePackage(
                    studentID: main.id, observedActivePackageID: nil, name: "私教 24 次卡", totalCredits: 24,
                    startDate: nil, endDate: nil)
                for week in 0..<8 {
                    let upper = week % 2 == 0
                    _ = try await session(
                        main.id, daysAgo: 84 - week * 7,
                        upper
                            ? [(benchID, 50 + week * 2), (overheadID, 30 + week), (pulldownID, 40 + week * 2)]
                            : [(squatID, 60 + week * 3), (deadliftID, 70 + week * 3)])
                }
                for (index, daysAgo) in [21, 14, 7, 3].enumerated() {
                    setDaysAgo(daysAgo)
                    let booked = try await appointments.createSingle(
                        studentID: main.id, date: today.addingDays(-daysAgo, calendar: calendar),
                        startTime: LocalTime(hour: 19, minute: 0), reminderEnabled: false,
                        reminderLeadMinutes: nil, overrideConflict: true)
                    _ = try await appointments.startTraining(appointmentID: booked.id)
                    let done = try await trainedSession(
                        studentID: main.id,
                        exercises: index % 2 == 0 ? [benchID, inclineID] : [squatID, deadliftID],
                        base: 62 + index * 4, using: sessions)
                    _ = try await appointments.completeSession(appointmentID: booked.id)
                    try await credits.debitOnSessionComplete(packageID: mainPackage.id, sessionID: done.id)
                }
                setDaysAgo(0)
                for (days, value) in [(60, "76.8"), (45, "76.1"), (30, "75.6"), (15, "75.0"), (2, "74.5")] {
                    try await body.recordMeasurement(
                        studentID: main.id, metricID: BuiltInBodyMetric.weight.id,
                        value: value, enteredUnit: "kg", at: Date().addingTimeInterval(-Double(days) * 86_400))
                }
                for (days, value) in [(60, "19.5"), (30, "18.6"), (2, "17.8")] {
                    try await body.recordMeasurement(
                        studentID: main.id, metricID: BuiltInBodyMetric.bodyFatPercent.id,
                        value: value, enteredUnit: "%", at: Date().addingTimeInterval(-Double(days) * 86_400))
                }

                // Other students, each trained within the last two weeks with a healthy package.
                let roster: [(String, StudentSex, String, Int, [(Int, [(StableExerciseID, Int)])])] = [
                    (
                        "陈佳宁", .female, "减脂塑形", 10,
                        [
                            (35, [(squatID, 30)]), (28, [(legPressID, 60)]), (21, [(romanianID, 35)]),
                            (14, [(squatID, 36)]), (8, [(legPressID, 72), (pulldownID, 30)]),
                        ]
                    ),
                    (
                        "苏明哲", .male, "体态改善", 12,
                        [(24, [(rowID, 40)]), (17, [(pulldownID, 45)]), (10, [(rowID, 46)])]
                    ),
                    (
                        "周雨桐", .female, "提升体能", 8,
                        [(13, [(legPressID, 50)]), (6, [(pulldownID, 28), (romanianID, 30)])]
                    ),
                    ("何嘉伟", .male, "增肌", 6, [(3, [(benchID, 45), (overheadID, 28)])]),
                ]
                var rosterIDs: [StableUUID] = []
                for (name, sex, goal, total, history) in roster {
                    let student = try await students.create(
                        draft: StudentDraft(displayName: name, sex: sex, trainingGoal: goal))
                    _ = try await credits.createActivePackage(
                        studentID: student.id, observedActivePackageID: nil, name: nil, totalCredits: total,
                        startDate: nil, endDate: nil)
                    for (daysAgo, plan) in history {
                        _ = try await session(student.id, daysAgo: daysAgo, plan)
                    }
                    rosterIDs.append(student.id)
                }
                setDaysAgo(0)

                // Today (10:00 onwards) and the rest of the week.
                let todayPlan: [(Int, Int, Int)] = [(10, 0, 0), (11, 30, 1), (14, 0, 2), (16, 0, 3), (18, 30, 4)]
                let everyone = [main.id] + rosterIDs
                for (hour, minute, who) in todayPlan {
                    _ = try await appointments.createSingle(
                        studentID: everyone[who], date: today,
                        startTime: LocalTime(hour: hour, minute: minute), reminderEnabled: false,
                        reminderLeadMinutes: nil, overrideConflict: true)
                }
                let week: [(Int, Int, Int, Int)] = [
                    (1, 9, 0, 1), (1, 15, 0, 0), (2, 10, 0, 2), (2, 17, 0, 4), (3, 9, 30, 0),
                    (3, 14, 0, 3), (4, 10, 0, 1), (4, 18, 0, 2), (5, 9, 0, 4), (5, 11, 0, 0),
                ]
                for (offset, hour, minute, who) in week {
                    _ = try await appointments.createSingle(
                        studentID: everyone[who], date: today.addingDays(offset, calendar: calendar),
                        startTime: LocalTime(hour: hour, minute: minute), reminderEnabled: false,
                        reminderLeadMinutes: nil, overrideConflict: true)
                }

                // A session in progress for the training screenshot: two exercises confirmed, one
                // set still pending.
                let live = try await sessions.startOrOpen(studentID: main.id)
                let bench = try await sessions.addCatalogExercise(sessionID: live.id, itemID: benchID)
                try await recordSets(bench, base: 72, using: sessions)
                let incline = try await sessions.addCatalogExercise(sessionID: live.id, itemID: inclineID)
                try await recordSets(incline, base: 58, using: sessions)
                if let exerciseID = incline.exercises.last?.id {
                    _ = try await sessions.addSet(
                        sessionID: live.id, exerciseID: exerciseID,
                        input: TrainingSetInput(
                            recordMode: .weightReps, weightValue: "62", repetitionCount: "8",
                            unit: .kilograms))
                }
                return true
            } catch {
                return false
            }
        }
    }
#endif

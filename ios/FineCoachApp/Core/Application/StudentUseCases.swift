import Foundation

public struct StudentUseCases: Sendable {
    private let repository: CoreDataStudentRepository
    private let clock: any Clock
    private let widgetSnapshots: any WidgetSnapshotPublishing
    private let ids: any IDGenerator
    private let notifications: NotificationScheduler

    public init(
        repository: CoreDataStudentRepository,
        clock: any Clock,
        ids: any IDGenerator,
        widgetSnapshots: any WidgetSnapshotPublishing = NoopWidgetSnapshotPublisher(),
        notifications: NotificationScheduler = NotificationScheduler(
            notificationCenter: SystemNotificationAdapter(), calendarProvider: SystemLocalCalendarProvider())
    ) {
        self.repository = repository
        self.clock = clock
        self.ids = ids
        self.widgetSnapshots = widgetSnapshots
        self.notifications = notifications
    }

    public func create(draft: StudentDraft) async throws -> Student {
        let student = try draft.makeStudent(id: StableUUID(ids.makeID()), now: clock.nowUTC())
        return try await repository.create(student)
    }

    public func update(id: StableUUID, draft: StudentDraft) async throws -> Student {
        let current = try await repository.student(id: id)
        let updated = try current.updating(from: draft, now: clock.nowUTC())
        let saved = try await repository.update(updated)
        if saved.displayName != current.displayName { await widgetSnapshots.refresh() }
        return saved
    }

    public func student(id: StableUUID) async throws -> Student {
        try await repository.student(id: id)
    }

    public func searchActive(query: String) async throws -> [Student] {
        try await repository.searchActive(displayNameQuery: query)
    }

    public func listArchived() async throws -> [Student] {
        try await repository.listArchived()
    }

    public func archive(id: StableUUID) async throws -> Student {
        let current = try await repository.student(id: id)
        let saved = try await repository.archive(current, now: clock.nowUTC())
        await widgetSnapshots.refresh()
        return saved
    }

    public func restore(id: StableUUID) async throws -> Student {
        let current = try await repository.student(id: id)
        return try await repository.restore(current, now: clock.nowUTC())
    }

    public func deletionImpact(id: StableUUID) async throws -> StudentDeletionImpact {
        try await repository.deletionImpact(id: id)
    }

    public func delete(id: StableUUID, confirmedDisplayName: String) async throws {
        let removedIDs = try await repository.delete(id: id, confirmedDisplayName: confirmedDisplayName)
        await notifications.remove(appointmentIDs: removedIDs)
        await widgetSnapshots.refresh()
    }

    @discardableResult
    func cleanupOrphanScheduling(force: Bool = false) async throws -> Bool {
        guard let removedIDs = try await repository.removeOrphanScheduling(force: force) else { return false }
        await notifications.remove(appointmentIDs: removedIDs)
        await widgetSnapshots.refresh()
        // Only mark after deletion committed and its external side effects ran. A
        // failure here leaves the idempotent repair eligible for the next launch.
        try await repository.markOrphanSchedulingCleanupCompleted()
        return true
    }

    public func inProgressTraining() async throws -> InProgressTrainingSummary? {
        try await repository.inProgressTraining()
    }

    public func inProgressTraining(studentID: StableUUID) async throws -> InProgressTrainingSummary? {
        try await repository.inProgressTraining(studentID: studentID)
    }

    public func inProgressTrainings() async throws -> [InProgressTrainingSummary] {
        try await repository.inProgressTrainings()
    }

    public func isOnboardingCompleted() async throws -> Bool {
        try await repository.isOnboardingCompleted()
    }

    public func completeOnboarding() async throws {
        try await repository.markOnboardingCompleted()
    }
}

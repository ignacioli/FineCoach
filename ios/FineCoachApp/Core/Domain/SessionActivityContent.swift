import ActivityKit
import Foundation

public struct SessionActivityAttributes: ActivityAttributes, Sendable {
    public struct ContentState: Codable, Hashable, Sendable {
        public let exerciseName: String
        public let completedSetCount: Int
        public let restEndsAt: Date?

        public init(exerciseName: String, completedSetCount: Int, restEndsAt: Date?) {
            self.exerciseName = exerciseName
            self.completedSetCount = completedSetCount
            self.restEndsAt = restEndsAt
        }

        // Keep the allowlisted key present even when there is no rest.
        public func encode(to encoder: any Encoder) throws {
            var values = encoder.container(keyedBy: CodingKeys.self)
            try values.encode(exerciseName, forKey: .exerciseName)
            try values.encode(completedSetCount, forKey: .completedSetCount)
            try values.encode(restEndsAt, forKey: .restEndsAt)
        }
    }

    public let sessionID: String

    public init(sessionID: String) { self.sessionID = sessionID }
}

/// Presentation depends only on the allowlisted content and an explicit instant.
public enum SessionActivityContent {
    public static func title(_ content: SessionActivityAttributes.ContentState, bundle: Bundle = .main) -> String {
        content.exerciseName.isEmpty
            ? String(localized: "activity.session.generic", bundle: bundle) : content.exerciseName
    }

    public static func isOverdue(_ content: SessionActivityAttributes.ContentState, now: Date) -> Bool {
        content.restEndsAt.map { $0 <= now } ?? false
    }

    public static func secondaryText(
        _ content: SessionActivityAttributes.ContentState, now: Date, bundle: Bundle = .main
    ) -> String? {
        guard content.completedSetCount > 0 else { return nil }
        let key: String.LocalizationValue
        if content.restEndsAt == nil {
            key = "activity.session.completed"
        } else if isOverdue(content, now: now) {
            key = "activity.session.restEnded"
        } else {
            key = "activity.session.resting"
        }
        return countText(key, count: content.completedSetCount, bundle: bundle)
    }

    public static var overdueLabel: String { overdueText() }

    public static func overdueText(bundle: Bundle = .main) -> String {
        String(localized: "activity.session.overdue", bundle: bundle)
    }

    public static func compactTrailingText(
        _ content: SessionActivityAttributes.ContentState, now: Date, bundle: Bundle = .main
    ) -> String {
        guard let end = content.restEndsAt else {
            return countText("activity.session.setCount", count: content.completedSetCount, bundle: bundle)
        }
        let overdue = end <= now
        let seconds = overdue ? Int(floor(now.timeIntervalSince(end))) : Int(ceil(end.timeIntervalSince(now)))
        return (overdue ? "+" : "") + String(format: "%d:%02d", seconds / 60, seconds % 60)
    }

    private static func countText(_ key: String.LocalizationValue, count: Int, bundle: Bundle) -> String {
        // Explicit localization bundles must also select that language's plural rules.
        let locale =
            bundle.bundleURL.pathExtension == "lproj"
            ? Locale(identifier: bundle.bundleURL.deletingPathExtension().lastPathComponent) : .current
        return String(format: String(localized: key, bundle: bundle), locale: locale, Int64(count))
    }

    public static func url(sessionID: String) -> URL? {
        guard let id = UUID(uuidString: sessionID) else { return nil }
        return URL(string: "finecoach://session/\(id.uuidString.lowercased())")
    }
}

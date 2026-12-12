import Foundation

public enum DomainError: Error, Equatable, LocalizedError, Sendable {
    case emptyText
    case textTooLong(maximumBytes: Int)
    case invalidDecimal
    case invalidNumber
    case invalidUnit
    case invalidMode
    case invalidState
    case invalidIdentifier
    case conflict
    case notFound
    case staleRevision
    case protectedDataUnavailable
    case persistenceFailed
    case randomSourceFailed
    case invalidFileOperation
    case incompatibleInput
    case recurrenceLimitExceeded
    case overlapConflict

    public var errorDescription: String? {
        switch self {
        case .emptyText:
            return String(localized: "error.domainError.emptyText")
        case .textTooLong:
            return String(localized: "error.domainError.textTooLong")
        case .invalidDecimal, .invalidNumber:
            return String(localized: "error.domainError.invalidNumber")
        case .invalidUnit:
            return String(localized: "error.domainError.invalidUnit")
        case .invalidMode:
            return String(localized: "error.domainError.invalidMode")
        case .invalidState:
            return String(localized: "error.domainError.invalidState")
        case .invalidIdentifier:
            return String(localized: "error.domainError.invalidIdentifier")
        case .conflict:
            return String(localized: "error.domainError.conflict")
        case .notFound:
            return String(localized: "error.domainError.notFound")
        case .staleRevision:
            return String(localized: "error.domainError.staleRevision")
        case .protectedDataUnavailable:
            return String(localized: "error.domainError.protectedData")
        case .persistenceFailed:
            return String(localized: "error.domainError.persistence")
        case .randomSourceFailed:
            return String(localized: "error.domainError.randomSource")
        case .invalidFileOperation:
            return String(localized: "error.domainError.fileOperation")
        case .incompatibleInput:
            return String(localized: "error.domainError.incompatible")
        case .recurrenceLimitExceeded:
            return String(localized: "error.domainError.recurrenceLimit")
        case .overlapConflict:
            return String(localized: "error.domainError.overlap")
        }
    }
}

import Foundation

public enum BackupError: Error, Equatable, LocalizedError, Sendable {
    case invalidHeader
    case unsupportedVersion
    /// M1B-FR-034/D-015: the file's payload schema version is older than this
    /// build's `minimumSupportedPayloadSchemaVersion` -- i.e. it predates
    /// Revision 1.2's training-focus/recurrence field changes. Distinct from
    /// `.unsupportedVersion` (structurally incompatible/corrupt) so the coach
    /// gets the specific, honest "this is an old backup" message rather than
    /// a generic read failure.
    case incompatiblePayloadVersion
    case authenticationFailed
    case limitExceeded
    case invalidPassword
    case invalidState

    public var errorDescription: String? {
        switch self {
        case .invalidHeader, .unsupportedVersion:
            return String(localized: "error.fineCoachBackupV1.unreadable")
        case .incompatiblePayloadVersion:
            return String(localized: "error.fineCoachBackupV1.legacy")
        case .authenticationFailed:
            return String(localized: "error.fineCoachBackupV1.authentication")
        case .limitExceeded:
            return String(localized: "error.fineCoachBackupV1.sizeLimit")
        case .invalidPassword:
            return String(localized: "error.fineCoachBackupV1.passphrase")
        case .invalidState:
            return String(localized: "error.fineCoachBackupV1.unavailable")
        }
    }
}

public enum FineCoachBackupV1 {
    public static let magic = Data("FCBK".utf8)
    public static let headerLength: UInt16 = 82
    public static let containerVersion: UInt16 = 1
    /// The payload schema version THIS BUILD WRITES into new backups.
    /// Revision 1.2 (D-M1B-009) raises this from 2 to 3: the training-focus
    /// (free text -> Set<BodyPart>) and recurrence (weekdays -> intervalDays)
    /// field changes are backup-incompatible breaking changes, not additive
    /// ones -- the 82-byte header shape and the KDF/AEAD contract below are
    /// UNCHANGED and MUST NEVER change here.
    public static let payloadSchemaVersion: UInt16 = 3
    /// The oldest payload schema THIS BUILD CAN STILL READ. Revision 1.2/
    /// D-M1B-009 tightens this to equal `payloadSchemaVersion` itself: MUST
    /// NOT read forward from ANY older schema (neither M1-A's 1 nor the
    /// pre-Revision-1.2 M1-B's 2) -- both would require silently
    /// parsing/discarding/guessing at fields this build no longer
    /// understands the old shape of, which spec/D-015 explicitly forbids.
    /// A file below this version MUST be rejected with `.incompatiblePayloadVersion`
    /// (M1B-FR-034), never parsed.
    public static let minimumSupportedPayloadSchemaVersion: UInt16 = 3
    /// The reader version THIS BUILD WRITES into new backups' header, i.e.
    /// what a reader needs to safely parse them. Also doubles as the
    /// upper bound this build itself supports when READING an incoming
    /// header: a file declaring a newer `minimumReaderVersion` than this
    /// MUST fail closed (`unsupportedVersion`) rather than silently ignore
    /// sections it does not understand. Kept equal to `payloadSchemaVersion`
    /// per D-M1B-009's tightened "only exact version, no forward-read" rule.
    public static let minimumReaderVersion: UInt16 = 3
    public static let kdfID: UInt8 = 1
    public static let aeadID: UInt8 = 1
    public static let iterations: UInt32 = 600_000
    public static let chunkSize: UInt32 = 1_048_576
    public static let tagSize = 16
}

public struct FineCoachBackupHeader: Equatable, Sendable {
    public let magic: Data
    public let containerVersion: UInt16
    public let headerLength: UInt16
    public let payloadSchemaVersion: UInt16
    public let kdfID: UInt8
    public let aeadID: UInt8
    public let iterations: UInt32
    public let salt: Data
    public let noncePrefix: Data
    public let chunkSize: UInt32
    public let plaintextLength: UInt64
    public let recordCount: UInt64
    public let chunkCount: UInt32
    public let minimumReaderVersion: UInt16

    public init(
        magic: Data,
        containerVersion: UInt16,
        headerLength: UInt16,
        payloadSchemaVersion: UInt16,
        kdfID: UInt8,
        aeadID: UInt8,
        iterations: UInt32,
        salt: Data,
        noncePrefix: Data,
        chunkSize: UInt32,
        plaintextLength: UInt64,
        recordCount: UInt64,
        chunkCount: UInt32,
        minimumReaderVersion: UInt16
    ) {
        self.magic = magic
        self.containerVersion = containerVersion
        self.headerLength = headerLength
        self.payloadSchemaVersion = payloadSchemaVersion
        self.kdfID = kdfID
        self.aeadID = aeadID
        self.iterations = iterations
        self.salt = salt
        self.noncePrefix = noncePrefix
        self.chunkSize = chunkSize
        self.plaintextLength = plaintextLength
        self.recordCount = recordCount
        self.chunkCount = chunkCount
        self.minimumReaderVersion = minimumReaderVersion
    }

    public func encode() -> Data {
        var data = Data()
        data.reserveCapacity(Int(FineCoachBackupV1.headerLength))
        data.append(magic)
        data.appendBE(containerVersion)
        data.appendBE(headerLength)
        data.appendBE(payloadSchemaVersion)
        data.append(kdfID)
        data.append(aeadID)
        data.appendBE(iterations)
        data.append(salt)
        data.append(noncePrefix)
        data.appendBE(chunkSize)
        data.appendBE(plaintextLength)
        data.appendBE(recordCount)
        data.appendBE(chunkCount)
        data.appendBE(minimumReaderVersion)
        return data
    }

    public static func parse(_ data: Data) throws -> FineCoachBackupHeader {
        guard data.count == Int(FineCoachBackupV1.headerLength) else {
            throw BackupError.invalidHeader
        }
        return try decodeFields(data)
    }

    fileprivate static func decodeFields(_ data: Data) throws -> FineCoachBackupHeader {
        guard data.count >= Int(FineCoachBackupV1.headerLength) else {
            throw BackupError.invalidHeader
        }
        let magic = data.subdata(in: 0..<4)
        guard magic == FineCoachBackupV1.magic else {
            throw BackupError.invalidHeader
        }
        let headerLength = data.u16BE(at: 6)
        guard headerLength == FineCoachBackupV1.headerLength else {
            throw BackupError.invalidHeader
        }
        let salt = data.subdata(in: 16..<48)
        let noncePrefix = data.subdata(in: 48..<56)
        guard salt.count == 32, noncePrefix.count == 8 else {
            throw BackupError.invalidHeader
        }
        let header = FineCoachBackupHeader(
            magic: magic,
            containerVersion: data.u16BE(at: 4),
            headerLength: headerLength,
            payloadSchemaVersion: data.u16BE(at: 8),
            kdfID: data[10],
            aeadID: data[11],
            iterations: data.u32BE(at: 12),
            salt: salt,
            noncePrefix: noncePrefix,
            chunkSize: data.u32BE(at: 56),
            plaintextLength: data.u64BE(at: 60),
            recordCount: data.u64BE(at: 68),
            chunkCount: data.u32BE(at: 76),
            minimumReaderVersion: data.u16BE(at: 80)
        )
        try header.validateVersionFields()
        return header
    }

    /// D-M1B-009 (supersedes T043's forward-compat promise): a file whose
    /// `payloadSchemaVersion` is older than `minimumSupportedPayloadSchemaVersion`
    /// (which now equals `payloadSchemaVersion` itself -- no forward-read range
    /// at all) is a pre-Revision-1.2 backup and MUST be rejected with the
    /// specific `.incompatiblePayloadVersion` (M1B-FR-034), checked and thrown
    /// BEFORE any other structural check -- this reader never even attempts to
    /// parse such a file's contents. Every other structural mismatch
    /// (container version, an unexpectedly NEWER payload/reader version than
    /// this build knows about, KDF/AEAD/iteration mismatch) remains the
    /// generic `.unsupportedVersion` fail-closed guard.
    fileprivate func validateVersionFields() throws {
        guard payloadSchemaVersion >= FineCoachBackupV1.minimumSupportedPayloadSchemaVersion else {
            throw BackupError.incompatiblePayloadVersion
        }
        guard containerVersion == FineCoachBackupV1.containerVersion,
            payloadSchemaVersion <= FineCoachBackupV1.payloadSchemaVersion,
            minimumReaderVersion <= FineCoachBackupV1.minimumReaderVersion,
            kdfID == FineCoachBackupV1.kdfID,
            aeadID == FineCoachBackupV1.aeadID,
            iterations == FineCoachBackupV1.iterations
        else {
            throw BackupError.unsupportedVersion
        }
    }
}

public enum BackupSecurityCeiling {
    public static let maxPlaintextBytes: UInt64 = 512 * 1024 * 1024
    public static let maxChunkCount: UInt32 = 512
    public static let maxRecordBytes: UInt32 = 1 * 1024 * 1024
    public static let maxRecordCount: UInt64 = 2_000_000
    public static let maxStudents = 50_000
    public static let maxExercises = 100_000
    public static let maxSessions = 250_000
    public static let maxSessionExercises = 500_000
    public static let maxSets = 1_000_000
    public static let maxRelationshipEdges = 3_000_000
    public static let maxSettings = 10_000
    public static let maxAppointments = 200_000
    public static let maxRecurrenceSeries = 50_000
    public static let maxCoursePackages = 100_000
    public static let maxCreditAdjustments = 500_000
    public static let maxTrainingTemplates = 20_000
    public static let maxTemplateExercises = 200_000
    public static let maxSessionSections = 200_000
    public static let maxBodyMetrics = 50_000
    public static let maxBodyMeasurements = 1_000_000
    public static let maxStringUTF8Bytes = 64 * 1024
    public static let maxJSONDepth = 16
    public static let maxAppManagedTempBytes: UInt64 = 2 * 1024 * 1024 * 1024
    public static let restoreFreeBytesOverhead: UInt64 = 256 * 1024 * 1024

    public static func requiredFreeBytes(plaintextLength: UInt64) -> UInt64 {
        let triple = plaintextLength.multipliedReportingOverflow(by: 3)
        if triple.overflow {
            return UInt64.max
        }
        let total = triple.partialValue.addingReportingOverflow(restoreFreeBytesOverhead)
        return total.overflow ? UInt64.max : total.partialValue
    }

    public static func validateHeader(_ header: FineCoachBackupHeader) throws {
        try header.validateVersionFields()
        guard header.chunkSize == FineCoachBackupV1.chunkSize else {
            throw BackupError.invalidHeader
        }
        guard header.chunkCount > 0, header.chunkCount <= maxChunkCount else {
            throw BackupError.limitExceeded
        }
        guard header.plaintextLength > 0, header.plaintextLength <= maxPlaintextBytes else {
            throw BackupError.limitExceeded
        }
        guard header.recordCount <= maxRecordCount else {
            throw BackupError.limitExceeded
        }
        let chunkSize = UInt64(header.chunkSize)
        let previousChunks = UInt64(header.chunkCount - 1)
        let minExclusive = previousChunks.multipliedReportingOverflow(by: chunkSize)
        let maxInclusive = UInt64(header.chunkCount).multipliedReportingOverflow(by: chunkSize)
        if minExclusive.overflow || maxInclusive.overflow {
            throw BackupError.limitExceeded
        }
        guard header.plaintextLength > minExclusive.partialValue,
            header.plaintextLength <= maxInclusive.partialValue
        else {
            throw BackupError.invalidHeader
        }
    }
}

public enum BackupJSONCanonicalization {
    public static func canonicalUTF8(_ value: Any) throws -> Data {
        var output = Data()
        try append(value, to: &output, depth: 0)
        return output
    }

    private static func append(_ value: Any, to output: inout Data, depth: Int) throws {
        guard depth <= BackupSecurityCeiling.maxJSONDepth else {
            throw BackupError.limitExceeded
        }
        if let string = value as? String {
            try appendString(string, to: &output)
            return
        }
        if let number = value as? NSNumber, CFGetTypeID(number) == CFBooleanGetTypeID() {
            output.append(contentsOf: (number.boolValue ? "true" : "false").utf8)
            return
        }
        if let number = value as? Int {
            output.append(contentsOf: String(number).utf8)
            return
        }
        if let number = value as? UInt {
            output.append(contentsOf: String(number).utf8)
            return
        }
        if let number = value as? NSNumber {
            output.append(contentsOf: number.stringValue.utf8)
            return
        }
        if value is NSNull {
            output.append(contentsOf: "null".utf8)
            return
        }
        if let array = value as? [Any] {
            output.append(UInt8(ascii: "["))
            for (index, element) in array.enumerated() {
                if index > 0 {
                    output.append(UInt8(ascii: ","))
                }
                try append(element, to: &output, depth: depth + 1)
            }
            output.append(UInt8(ascii: "]"))
            return
        }
        if let array = value as? [String] {
            output.append(UInt8(ascii: "["))
            for (index, element) in array.enumerated() {
                if index > 0 {
                    output.append(UInt8(ascii: ","))
                }
                try append(element, to: &output, depth: depth + 1)
            }
            output.append(UInt8(ascii: "]"))
            return
        }
        if let array = value as? NSArray {
            output.append(UInt8(ascii: "["))
            for (index, element) in array.enumerated() {
                if index > 0 {
                    output.append(UInt8(ascii: ","))
                }
                try append(element, to: &output, depth: depth + 1)
            }
            output.append(UInt8(ascii: "]"))
            return
        }
        if let object = value as? [String: Any] {
            try appendObject(object, to: &output, depth: depth)
            return
        }
        if let object = value as? NSDictionary {
            var bridged: [String: Any] = [:]
            for (key, item) in object {
                guard let stringKey = key as? String else {
                    throw BackupError.invalidState
                }
                bridged[stringKey] = item
            }
            try appendObject(bridged, to: &output, depth: depth)
            return
        }
        throw BackupError.invalidState
    }

    private static func appendObject(_ object: [String: Any], to output: inout Data, depth: Int) throws {
        let keys = object.keys.sorted { lhs, rhs in
            lhs.utf16.lexicographicallyPrecedes(rhs.utf16)
        }
        output.append(UInt8(ascii: "{"))
        for (index, key) in keys.enumerated() {
            if index > 0 {
                output.append(UInt8(ascii: ","))
            }
            try appendString(key, to: &output)
            output.append(UInt8(ascii: ":"))
            try append(object[key] as Any, to: &output, depth: depth + 1)
        }
        output.append(UInt8(ascii: "}"))
    }

    private static func appendString(_ string: String, to output: inout Data) throws {
        let utf8Count = string.utf8.count
        guard utf8Count <= BackupSecurityCeiling.maxStringUTF8Bytes else {
            throw BackupError.limitExceeded
        }
        output.append(UInt8(ascii: "\""))
        for scalar in string.unicodeScalars {
            switch scalar.value {
            case 0x22:
                output.append(contentsOf: "\\\"".utf8)
            case 0x5C:
                output.append(contentsOf: "\\\\".utf8)
            case 0x08:
                output.append(contentsOf: "\\b".utf8)
            case 0x0C:
                output.append(contentsOf: "\\f".utf8)
            case 0x0A:
                output.append(contentsOf: "\\n".utf8)
            case 0x0D:
                output.append(contentsOf: "\\r".utf8)
            case 0x09:
                output.append(contentsOf: "\\t".utf8)
            case 0x00..<0x20, 0x2028, 0x2029:
                let hex = String(format: "\\u%04x", scalar.value)
                output.append(contentsOf: hex.utf8)
            default:
                output.append(contentsOf: String(scalar).utf8)
            }
        }
        output.append(UInt8(ascii: "\""))
    }
}

public enum BackupContainerReader {
    public static func inspectHeader(_ fileData: Data) throws -> FineCoachBackupHeader {
        guard fileData.count >= Int(FineCoachBackupV1.headerLength) else {
            throw BackupError.invalidHeader
        }
        return try FineCoachBackupHeader.decodeFields(
            fileData.prefix(Int(FineCoachBackupV1.headerLength))
        )
    }

    public static func expectedContainerByteCount(header: FineCoachBackupHeader) throws -> UInt64 {
        try BackupSecurityCeiling.validateHeader(header)
        let tagBytes = UInt64(header.chunkCount).multipliedReportingOverflow(
            by: UInt64(FineCoachBackupV1.tagSize)
        )
        let payload = header.plaintextLength.addingReportingOverflow(tagBytes.partialValue)
        let expected = UInt64(FineCoachBackupV1.headerLength).addingReportingOverflow(payload.partialValue)
        if tagBytes.overflow || payload.overflow || expected.overflow {
            throw BackupError.limitExceeded
        }
        return expected.partialValue
    }

    public static func rejectTrailingOrReorderedChunks(
        header: FineCoachBackupHeader,
        container: Data
    ) throws {
        let expected = try expectedContainerByteCount(header: header)
        guard UInt64(container.count) == expected else {
            throw BackupError.authenticationFailed
        }
    }
}

extension Data {
    fileprivate mutating func appendBE(_ value: UInt16) {
        append(UInt8(value >> 8))
        append(UInt8(value & 0xFF))
    }

    fileprivate mutating func appendBE(_ value: UInt32) {
        append(UInt8(truncatingIfNeeded: value >> 24))
        append(UInt8(truncatingIfNeeded: value >> 16))
        append(UInt8(truncatingIfNeeded: value >> 8))
        append(UInt8(truncatingIfNeeded: value))
    }

    fileprivate mutating func appendBE(_ value: UInt64) {
        append(UInt8(truncatingIfNeeded: value >> 56))
        append(UInt8(truncatingIfNeeded: value >> 48))
        append(UInt8(truncatingIfNeeded: value >> 40))
        append(UInt8(truncatingIfNeeded: value >> 32))
        append(UInt8(truncatingIfNeeded: value >> 24))
        append(UInt8(truncatingIfNeeded: value >> 16))
        append(UInt8(truncatingIfNeeded: value >> 8))
        append(UInt8(truncatingIfNeeded: value))
    }

    fileprivate func u16BE(at offset: Int) -> UInt16 {
        (UInt16(self[offset]) << 8) | UInt16(self[offset + 1])
    }

    fileprivate func u32BE(at offset: Int) -> UInt32 {
        (UInt32(self[offset]) << 24) | (UInt32(self[offset + 1]) << 16) | (UInt32(self[offset + 2]) << 8)
            | UInt32(self[offset + 3])
    }

    fileprivate func u64BE(at offset: Int) -> UInt64 {
        var value: UInt64 = 0
        for index in 0..<8 {
            value = (value << 8) | UInt64(self[offset + index])
        }
        return value
    }
}

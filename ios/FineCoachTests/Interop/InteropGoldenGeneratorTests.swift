import CryptoKit
import Foundation
import XCTest

@testable import FineCoach

/// Opt-in host generator. Every identity, password and text is fictional-data.
final class InteropGoldenGeneratorTests: XCTestCase {
    private struct Params: Decodable {
        let version: Int
        let meta: Tags
        let passwordNFC: String
        let passwordNFD: String
        let wrongPassword: String
        let saltHex: String
        let noncePrefixHex: String
        let uuidSeed: String
        let epochSeconds: Double
        let localDate: Day
        let text: String
        let dateInputs: [String]
        let uuidInputs: [String]
        let dateOffsets: [Double]
        let unicodeKeys: [String]
        let recurrenceRepeatCount: Int

        struct Tags: Decodable { let tags: [String] }
        struct Day: Decodable {
            let year: Int
            let month: Int
            let day: Int
        }

        var now: Date { Date(timeIntervalSince1970: epochSeconds) }
        var day: LocalDate {
            get throws { try LocalDate(year: localDate.year, month: localDate.month, day: localDate.day) }
        }

        func id(_ index: Int) throws -> StableUUID {
            let prefix = String(uuidSeed.prefix(24))
            return try XCTUnwrap(StableUUID(uuidString: prefix + String(format: "%012x", index)))
        }
    }

    private struct FixedRandom: SecureRandomSource {
        let salt: Data
        let nonce: Data

        func randomBytes(count: Int) throws -> Data {
            switch count {
            case 32: return salt
            case 8: return nonce
            default: throw BackupError.invalidState
            }
        }
    }

    private struct Vector: Encodable {
        let id: String
        let path: String
        let sha256: String
        let androidAdapter: String
        let iosAdapter: String
        let kind: String
        let passwordKey: String?
        let expectedPath: String?
        let expectedError: String?
    }

    private struct Manifest: Encodable {
        let version = 1
        let count: Int
        let meta = Metadata()
        let vectors: [Vector]

        struct Metadata: Encodable { let tags = ["fictional-data"] }
    }

    func testGenerateInteropGoldens() throws {
        let root = try outputRoot()
        let first = try generate(root: root)
        let second = try generate(root: root)
        try requireEqual(first, second, "Two independent generations must be byte-identical")

        // Preflight every destination before writing anything; never follow output symlinks.
        for path in first.keys {
            let destination = root.appendingPathComponent(path)
            try requireEqual(destination.resolvingSymlinksInPath().path, destination.path, "Output symlink")
        }
        for path in first.keys.sorted() where path != "manifest.json" {
            let destination = root.appendingPathComponent(path)
            try FileManager.default.createDirectory(
                at: destination.deletingLastPathComponent(), withIntermediateDirectories: true)
            try XCTUnwrap(first[path]).write(to: destination, options: .atomic)
        }
        // Publish the index last. A failed run is not a completed golden set.
        try XCTUnwrap(first["manifest.json"]).write(to: root.appendingPathComponent("manifest.json"), options: .atomic)
        for (path, data) in first {
            try requireEqual(try Data(contentsOf: root.appendingPathComponent(path)), data, "Readback: \(path)")
        }
    }

    private func outputRoot() throws -> URL {
        guard let raw = ProcessInfo.processInfo.environment["FC_GOLDEN_OUT"], raw.hasPrefix("/") else {
            throw XCTSkip("Opt-in generator: FC_GOLDEN_OUT must name an existing repository shared/contracts directory")
        }
        let root = URL(fileURLWithPath: raw, isDirectory: true).standardizedFileURL.resolvingSymlinksInPath()
        let repo = root.deletingLastPathComponent().deletingLastPathComponent()
        var directory: ObjCBool = false
        guard root.lastPathComponent == "contracts", root.deletingLastPathComponent().lastPathComponent == "shared",
            FileManager.default.fileExists(atPath: root.path, isDirectory: &directory), directory.boolValue,
            FileManager.default.fileExists(atPath: repo.appendingPathComponent(".git").path),
            FileManager.default.fileExists(
                atPath: repo.appendingPathComponent("ios/FineCoach.xcodeproj/project.pbxproj").path)
        else { throw XCTSkip("FC_GOLDEN_OUT is not an existing repository shared/contracts directory") }
        return root
    }

    private func generate(root: URL) throws -> [String: Data] {
        try requireEqual(FineCoachBackupV1.iterations, 600_000, "Frozen FCBK KDF iterations")
        try requireEqual(ArchiveFileV1.iterations, 600_000, "Frozen FCPA KDF iterations")
        var files: [String: Data] = [:]
        var vectors: [Vector] = []
        for format in ["fcbk", "fcpa"] {
            // Encrypted fixtures cannot carry the plaintext declaration in their body.
            files["\(format)/ios/fictional-data.txt"] = Data("fictional-data\n".utf8)
            let params = try JSONDecoder().decode(
                Params.self, from: Data(contentsOf: root.appendingPathComponent("\(format)/params.json")))
            try requireEqual(params.version, 1, "Parameter version")
            try requireEqual(params.meta.tags, ["fictional-data"], "Fictional declaration")
            let random = FixedRandom(salt: try hex(params.saltHex), nonce: try hex(params.noncePrefixHex))
            try requireEqual(random.salt.count, 32, "Salt length")
            try requireEqual(random.nonce.count, 8, "Nonce prefix length")
            try requireEqual(
                Array(params.passwordNFC.utf8) == Array(params.passwordNFD.utf8), false, "NFC/NFD input bytes differ")
            try requireEqual(
                try BackupPassword(importing: params.passwordNFC).utf8,
                try BackupPassword(importing: params.passwordNFD).utf8, "NFC equivalence")
            var base = Data()
            for (name, password) in [("nfc", params.passwordNFC), ("nfd", params.passwordNFD)] {
                let payload: Data
                let container: Data
                let decoded: Data
                let sectionWidth: Int
                if format == "fcbk" {
                    let inventory = try inventory(params)
                    payload = try BackupInventoryMapper.encodeFrames(inventory)
                    let count = try frameObjects(payload, sectionWidth: 1).count
                    container = try BackupContainerCodec.encrypt(
                        plaintext: payload, password: BackupPassword(creating: password), recordCount: UInt64(count),
                        random: random)
                    decoded = try BackupContainerCodec.decrypt(
                        container: container, password: BackupPassword(importing: password))
                    let restored = try BackupInventoryMapper.decodeFrames(decoded)
                    try requireEqual(restored, inventory, "FCBK importer inventory")
                    try requireEqual(try BackupInventoryMapper.encodeFrames(restored), payload, "FCBK round trip")
                    sectionWidth = 1
                } else {
                    let snapshot = try snapshot(params)
                    payload = try ArchiveFileCodec.encodePayload(snapshot).plaintext
                    container = try ArchiveFileCodec.encode(
                        snapshot: snapshot, password: ArchivePassword(creating: password), salt: random.salt,
                        noncePrefix: random.nonce)
                    let restored = try ArchiveFileCodec.decode(
                        file: container, password: ArchivePassword(importing: password))
                    try requireEqual(restored, snapshot, "FCPA codec snapshot")
                    decoded = try ArchiveFileCodec.encodePayload(restored).plaintext
                    sectionWidth = 2
                }
                try requireEqual(decoded, payload, "Decoded payload bytes")
                let sections = try frameObjects(payload, sectionWidth: sectionWidth).compactMap {
                    $0["section"] as? Int
                }
                try requireEqual(Set(sections), Set(1...(format == "fcbk" ? 16 : 8)), "Every payload section")
                let id = "\(format)-all-sections-\(name)"
                let path = "\(format)/ios/\(id).\(format)"
                let expectedPath = "\(format)/expected/\(id).json"
                let expected = try expectedPayload(payload, sectionWidth: sectionWidth)
                try requireEqual(
                    try expectedPayload(decoded, sectionWidth: sectionWidth), expected, "Normalized expected")
                files[path] = container
                files[expectedPath] = expected
                vectors.append(
                    Vector(
                        id: id, path: path, sha256: digest(container), androidAdapter: "s4.\(format)",
                        iosAdapter: "s4.\(format)", kind: "container",
                        passwordKey: name == "nfc" ? "passwordNFC" : "passwordNFD", expectedPath: expectedPath,
                        expectedError: nil))
                if name == "nfc" { base = container } else { try requireEqual(container, base, "NFC/NFD containers") }
            }
            try addErrors(format: format, base: base, params: params, files: &files, vectors: &vectors)
            let probe = try wireProbe(params, format: format)
            let path = "\(format)/ios/\(format)-wire.json"
            let expectedPath = "\(format)/expected/\(format)-wire.json"
            files[path] = probe
            files[expectedPath] = probe
            vectors.append(
                Vector(
                    id: "\(format)-wire", path: path, sha256: digest(probe), androidAdapter: "s4.\(format).wire",
                    iosAdapter: "s4.\(format).wire", kind: "wireProbe", passwordKey: nil, expectedPath: expectedPath,
                    expectedError: nil))
        }
        files["manifest.json"] = try encoder().encode(Manifest(count: vectors.count, vectors: vectors))
        return files
    }

    private func inventory(_ p: Params) throws -> BackupInventory {
        let now = p.now
        let student = try StudentDraft(displayName: p.text, sex: .undisclosed, privateCoachNote: p.text).makeStudent(
            id: p.id(1), now: now)
        let exerciseID = try StableExerciseID("fictional-data-custom-甲")
        let name = try NormalizedName("fictional-data 虚构动作甲")
        let catalog = try ExerciseCatalogItem(
            id: exerciseID, kind: .custom, canonicalName: name, recordMode: .weightReps,
            metadataVersion: "fictional-data-v1", lifecycle: .active, provenanceRef: nil, createdAtUTC: now,
            updatedAtUTC: now)
        let set = try TrainingSet(
            id: p.id(5), sessionExerciseID: p.id(4), orderIndex: 0, state: .completed, recordMode: .weightReps,
            weightValue: DecimalValue("12.50"), repetitionCount: DecimalValue("8"), durationSeconds: nil,
            unit: .kilograms, side: .none, leftValue: nil, rightValue: nil, createdAtUTC: now, updatedAtUTC: now,
            completedAtUTC: now)
        let exercise = try SessionExercise(
            id: p.id(4), sessionID: p.id(2), orderIndex: 1, sourceKind: .custom, sourceID: exerciseID,
            displayNameSnapshot: name, recordModeSnapshot: .weightReps, actionPrivateNote: ValidatedText(p.text),
            sectionID: p.id(3), sets: [set])
        let session = try Session(
            id: p.id(2), studentID: p.id(1), state: .completed, startedAtUTC: now, lastCheckpointUTC: now,
            elapsedSeconds: DecimalValue("3600"), interruptionStartedAtUTC: nil, durationNeedsReview: false,
            coachAdjustedDurationSeconds: nil, trainingFocus: [.chest], studentFacingSummary: ValidatedText(p.text),
            privateCoachNote: nil, revision: 1, createdAtUTC: now, updatedAtUTC: now, completedAtUTC: now,
            exercises: [exercise])
        let time = try LocalTime(hour: 8, minute: 0)
        let series = try [RecurrenceTermination.endDate(p.day), .repeatCount(p.recurrenceRepeatCount)].enumerated().map
        { index, termination in
            try RecurrenceSeries(
                id: p.id(10 + index), studentID: p.id(1), intervalDays: .everyWeek, termination: termination,
                defaultStartTime: time, createdAtUTC: now, updatedAtUTC: now)
        }
        let template = try TrainingTemplate(
            id: p.id(20), name: "fictional-data 虚构模板", trainingFocus: [.chest], createdAtUTC: now, updatedAtUTC: now)
        let templateExercise = try TemplateExercise(
            id: p.id(21), templateID: template.id, sectionID: nil, orderIndex: 0, sourceKind: .custom,
            sourceID: exerciseID, displayNameSnapshot: name, recordModeSnapshot: .weightReps,
            plannedSets: [
                TemplatePlannedSet(
                    recordMode: .weightReps, weightValue: DecimalValue("12.5"), repetitionCount: DecimalValue("8"),
                    unit: .kilograms)
            ])
        return try BackupInventory(
            students: [student], catalog: [catalog],
            preferences: [ExercisePreference(exerciseID: exerciseID, alias: name, isFavorite: true)],
            claims: [
                ExerciseNameClaim(
                    normalizedName: name.value, ownerKind: .custom, ownerID: exerciseID, scope: .activeCatalog)
            ],
            sessions: [BackupSessionRecord(session: session, appointmentID: p.id(6))],
            reports: [
                BackupShareReportRecord(
                    report: ShareReport.make(id: p.id(7), sessionID: session.id, generatedForRevision: 1, now: now),
                    modules: .privacySafeDefaults)
            ],
            settings: [BackupSettingRecord(key: "fictional-data", typedValue: p.text, schemaVersion: 1)],
            appointments: [
                Appointment(
                    id: p.id(6), studentID: student.id, seriesID: series[0].id, date: p.day, startTime: time,
                    status: .completed, linkedSessionID: session.id, trainingFocus: [.chest], createdAtUTC: now,
                    updatedAtUTC: now)
            ],
            recurrenceSeries: series,
            coursePackages: [
                CoursePackage(
                    id: p.id(8), studentID: student.id, name: ValidatedText("fictional-data 虚构课包"), totalCredits: 10,
                    remainingCreditsCache: 9, createdAtUTC: now, updatedAtUTC: now)
            ],
            creditAdjustments: [
                CreditAdjustment(
                    id: p.id(9), packageID: p.id(8), direction: .debit, amount: 1, reasonKind: .sessionComplete,
                    linkedSessionID: session.id, sourceEventKey: "fictional-data-session-complete", createdAtUTC: now)
            ],
            templates: [BackupTemplateRecord(template: template, exercises: [templateExercise])],
            sessionSections: [
                SessionSection(id: p.id(3), ownerKind: .session, ownerID: session.id, name: name, orderIndex: 0)
            ],
            bodyMetrics: [
                BodyMetricDefinition(
                    id: p.id(30), studentID: student.id, kind: .custom, name: "fictional-data 虚构指标",
                    unitRuleKind: .customUnit, currentUnit: "cm", lifecycle: .active, createdAtUTC: now,
                    updatedAtUTC: now)
            ],
            bodyMeasurements: [
                BodyMeasurement(
                    id: p.id(31), studentID: student.id, metricID: p.id(30), localCalendarDay: p.day,
                    value: DecimalValue("34.5"), enteredUnit: "cm", createdAtUTC: now, updatedAtUTC: now)
            ]
        )
    }

    private func snapshot(_ p: Params) throws -> ArchiveSnapshot {
        let modules = try ArchiveModuleSet(
            displayName: true, sex: true, bodyData: true, trainingRecords: true, trends: true, summaries: true,
            exerciseInfo: true)
        let counts = ArchiveCounts(
            student: 1, exercise: 1, session: 1, summary: 1, bodyMetric: 1, bodyMeasurement: 1, attribution: 1)
        let snapshot = try ArchiveSnapshot(
            manifest: ArchiveManifest(
                sourceID: p.id(100).rawValue, studentArchiveID: p.id(101).rawValue, snapshotAtUTC: p.now,
                modules: modules, counts: counts),
            student: ArchiveStudent(displayName: "fictional-data 虚构学员甲", sex: .undisclosed),
            exercises: [
                ArchiveExercise(
                    key: "e1", placeholderNumber: 1, kind: .builtIn, isAssisted: false,
                    info: ArchiveExerciseInfo(
                        name: "fictional-data 虚构动作", primaryMuscles: ["fictional-data 胸"], secondaryMuscles: [],
                        equipment: "fictional-data 杠铃"))
            ],
            sessions: [
                ArchiveSession(
                    key: "s1", localDate: p.day, completedAtUTC: p.now.addingTimeInterval(0.5), durationMinutes: 60,
                    trainingFocus: [.chest],
                    sections: [
                        ArchiveSection(
                            name: "fictional-data 虚构分节",
                            exercises: [
                                ArchiveSessionExercise(
                                    exerciseKey: "e1", recordMode: .weightReps,
                                    sets: [
                                        ArchiveSet(
                                            weightValue: DecimalValue("12.5"), repetitionCount: DecimalValue("8"),
                                            unit: .kilograms)
                                    ])
                            ])
                    ])
            ],
            summaries: [ArchiveSummary(localDate: p.day, sessionKey: "s1", text: p.text)],
            bodyMetrics: [ArchiveBodyMetric(key: "m1", kind: .custom, name: "fictional-data 虚构指标", unit: "cm")],
            bodyMeasurements: [
                ArchiveBodyMeasurement(metricKey: "m1", localDay: p.day, value: DecimalValue("34.5"), enteredUnit: "cm")
            ],
            attribution: ArchiveAttribution(
                sourceName: "fictional-data 虚构来源", licenseName: "fictional-data 虚构许可",
                licenseText: "fictional-data https://example.invalid/license", exerciseKeys: ["e1"])
        )
        try snapshot.validateIntegrity()
        return snapshot
    }

    private func addErrors(
        format: String, base: Data, params p: Params, files: inout [String: Data], vectors: inout [Vector]
    ) throws {
        let errors: [(String, String, String)] = [
            ("magic", "invalidHeader", "notAnArchive"),
            ("version", "unsupportedVersion", "incompatibleVersion"),
            ("wrong-password", "authenticationFailed", "wrongPasswordOrCorrupted"),
            ("tag", "authenticationFailed", "wrongPasswordOrCorrupted"),
            ("truncated", "authenticationFailed", "wrongPasswordOrCorrupted"),
            ("old-schema", "incompatiblePayloadVersion", "incompatibleVersion"),
            ("over-limit", "limitExceeded", "invalidArchive"),
        ]
        for (name, backupError, archiveError) in errors {
            var bytes = base
            switch name {
            case "magic": bytes[0] = 0
            case "version": bytes[5] = 2
            case "tag": bytes[bytes.count - 1] ^= 1
            case "truncated": bytes.removeLast()
            case "old-schema":
                bytes[8] = 0
                bytes[9] = format == "fcbk" ? 2 : 0
            case "over-limit": bytes.replaceSubrange(60..<68, with: repeatElement(UInt8(0xff), count: 8))
            default: break
            }
            let expectedError = format == "fcbk" ? backupError : archiveError
            let password = name == "wrong-password" ? p.wrongPassword : p.passwordNFC
            var observed: String?
            do {
                if format == "fcbk" {
                    _ = try BackupInventoryMapper.decodeFrames(
                        BackupContainerCodec.decrypt(container: bytes, password: BackupPassword(importing: password)))
                } else {
                    _ = try ArchiveFileCodec.decode(file: bytes, password: ArchivePassword(importing: password))
                }
            } catch let error as BackupError { observed = String(describing: error) } catch let error
                as ArchiveFileError
            { observed = String(describing: error) }
            try requireEqual(observed, expectedError, "Error vector \(format)-\(name)")
            let id = "\(format)-error-\(name)"
            let path = "\(format)/ios/\(id).\(format)"
            files[path] = bytes
            vectors.append(
                Vector(
                    id: id, path: path, sha256: digest(bytes), androidAdapter: "s4.\(format)",
                    iosAdapter: "s4.\(format)", kind: "container",
                    passwordKey: name == "wrong-password" ? "wrongPassword" : "passwordNFC", expectedPath: nil,
                    expectedError: expectedError))
        }
    }

    /// Records observations, never the Android pending-policy hypotheses. FCPA keys are
    /// ASCII in the schema, so its Unicode dictionary probe is explicitly not a snapshot.
    private func wireProbe(_ p: Params, format: String) throws -> Data {
        let keys = p.unicodeKeys.enumerated().map { (key: $0.element, value: "fictional-data-\($0.offset) \(p.text)") }
        // Swift String considers NFC/NFD equal; use distinct keys for a valid Dictionary.
        var dictionary: [String: String] = [:]
        for pair in keys { dictionary[pair.key + "-\(dictionary.count)"] = pair.value }
        let json = format == "fcbk" ? try BackupJSONCodec.canonical(dictionary) : try encoder().encode(dictionary)
        var dates: [[String: Any]] = []
        for input in p.dateInputs {
            var row: [String: Any] = ["input": input]
            do {
                let date: Date
                if format == "fcbk" {
                    date = try BackupJSONCodec.decoder().decode(Date.self, from: encoder().encode(input))
                } else {
                    date = try ArchiveWireCoding.date(from: input)
                }
                row["accepted"] = true
                row["encoded"] =
                    format == "fcbk"
                    ? String(decoding: try BackupJSONCodec.encoder().encode(date), as: UTF8.self)
                    : ArchiveWireCoding.string(from: date)
            } catch { row["accepted"] = false }
            dates.append(row)
        }
        let encodedDates: [[String: Any]] = try p.dateOffsets.map { offset in
            let date = p.now.addingTimeInterval(offset)
            return [
                "offset": offset,
                "encoded": format == "fcbk"
                    ? String(decoding: try BackupJSONCodec.encoder().encode(date), as: UTF8.self)
                    : ArchiveWireCoding.string(from: date),
            ]
        }
        let uuids: [[String: Any]] = try p.uuidInputs.map { input in
            let json = try encoder().encode(input)
            let decoded = try? BackupJSONCodec.decoder().decode(StableUUID.self, from: json)
            let archiveDecoded = UUID(uuidString: input)
            var row: [String: Any] = [
                "input": input, "accepted": format == "fcbk" ? decoded != nil : archiveDecoded != nil,
            ]
            if format == "fcbk", let decoded {
                row["encoded"] = String(decoding: try BackupJSONCodec.encoder().encode(decoded), as: UTF8.self)
            } else if format == "fcpa", let archiveDecoded {
                row["encoded"] = archiveDecoded.uuidString
            }
            return row
        }
        let terminations = try [RecurrenceTermination.endDate(p.day), .repeatCount(p.recurrenceRepeatCount)].map {
            String(decoding: try BackupJSONCodec.canonical($0), as: UTF8.self)
        }
        return try jsonData([
            "meta": ["tags": ["fictional-data"]], "kind": "wireProbe",
            "unicodeJSON": String(decoding: json, as: UTF8.self), "dateDecode": dates, "dateEncode": encodedDates,
            "uuidDecode": uuids, "recurrenceTerminationJSON": terminations,
        ])
    }

    private func expectedPayload(_ payload: Data, sectionWidth: Int) throws -> Data {
        try jsonData([
            "meta": ["tags": ["fictional-data"]], "plaintextSHA256": digest(payload),
            "frames": frameObjects(payload, sectionWidth: sectionWidth),
        ])
    }

    private func frameObjects(_ payload: Data, sectionWidth: Int) throws -> [[String: Any]] {
        var result: [[String: Any]] = []
        var offset = 0
        while offset < payload.count {
            let headerSize = sectionWidth + 4
            _ = try XCTUnwrap(offset + headerSize <= payload.count ? true : nil)
            var section = 0
            for index in 0..<sectionWidth { section = (section << 8) | Int(payload[offset + index]) }
            var length = 0
            for index in 0..<4 { length = (length << 8) | Int(payload[offset + sectionWidth + index]) }
            offset += headerSize
            _ = try XCTUnwrap(length <= payload.count - offset ? true : nil)
            let json = payload.subdata(in: offset..<(offset + length))
            result.append([
                "section": section, "jsonUTF8": String(decoding: json, as: UTF8.self),
                "value": try JSONSerialization.jsonObject(with: json),
            ])
            offset += length
        }
        return result
    }

    private func encoder() -> JSONEncoder {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys, .withoutEscapingSlashes]
        return encoder
    }

    private func jsonData(_ object: Any) throws -> Data {
        try JSONSerialization.data(withJSONObject: object, options: [.sortedKeys, .withoutEscapingSlashes])
    }

    private func digest(_ data: Data) -> String { SHA256.hash(data: data).map { String(format: "%02x", $0) }.joined() }

    private func hex(_ value: String) throws -> Data {
        let chars = Array(value)
        _ = try XCTUnwrap(chars.count.isMultiple(of: 2) ? true : nil)
        return try Data(
            stride(from: 0, to: chars.count, by: 2).map {
                try XCTUnwrap(UInt8(String(chars[$0...($0 + 1)]), radix: 16))
            })
    }

    private func requireEqual<T: Equatable>(
        _ lhs: T, _ rhs: T, _ message: String, file: StaticString = #filePath, line: UInt = #line
    ) throws {
        XCTAssertEqual(lhs, rhs, message, file: file, line: line)
        _ = try XCTUnwrap(lhs == rhs ? true : nil, message, file: file, line: line)
    }
}

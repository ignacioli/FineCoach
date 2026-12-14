import CoreData
import Foundation
import XCTest

@testable import FineCoach

// fictional-data: existing synthetic archive fixtures, isolated SQLite stores, and public Android vectors.
final class CrossLanguageInteropPersistenceTests: XCTestCase {
    private typealias Fixture = ArchiveExportFixtures
    private let zh = Locale(identifier: "zh-Hans")
    private let en = Locale(identifier: "en_US")
    private let password = "fictional-cross-language-passphrase"

    func testFCBKRestoresChineseAndEnglishSnapshotsWithoutTranslatingStoredNamesOrClaims() async throws {
        let source = try Fixture.Store(inMemory: false)
        do {
            try await Fixture.seed(source)
            let repository = CoreDataExerciseRepository(writer: source.writer)
            let aliasID = try StableExerciseID(Fixture.secondBuiltInID)
            _ = try await repository.setPreference(
                exerciseID: aliasID, alias: "Fictional Coach Alias", isFavorite: nil, isHidden: nil)
            let original = try await collect(source)
            let zhPayload = try BackupInventoryMapper.encodeFrames(original)
            let container = try encrypt(zhPayload)
            let decoded = try BackupInventoryMapper.decodeFrames(
                BackupContainerCodec.decrypt(
                    container: container,
                    password: BackupPassword(importing: password)))
            let destination = try Fixture.Store(inMemory: false)
            do {
                try await destination.writer.transaction { context in
                    _ = try CandidateGenerationBuilder.apply(decoded, in: context)
                }
                let restored = try await collect(destination)
                try assertSameFrames(zhPayload, BackupInventoryMapper.encodeFrames(restored))
                let aliases = try await CoreDataExerciseRepository(writer: destination.writer).aliases()
                let english = names(restored, locale: en, aliases: aliases)
                XCTAssertTrue(english.contains("Barbell Incline Bench Press"))
                XCTAssertTrue(english.contains("Fictional Coach Alias"))
                XCTAssertTrue(english.contains(Fixture.customExerciseName))
                XCTAssertEqual(try canonicalCatalog(restored), try canonicalCatalog(original))
                XCTAssertEqual(Set(restored.claims), Set(original.claims))
                XCTAssertEqual(restored.claims.count, original.claims.count)
                XCTAssertFalse(
                    restored.claims.contains {
                        $0.ownerKind == .builtIn && $0.normalizedName == "Barbell Incline Bench Press"
                    })
                // Rendering in English must not change an export from the same durable store.
                let enPayload = try BackupInventoryMapper.encodeFrames(try await collect(destination))
                try assertSameFrames(zhPayload, enPayload)
                let englishSnapshots = try replacingBuiltInSnapshot(
                    in: restored,
                    sourceID: Fixture.builtInID, name: "Barbell Incline Bench Press")
                let enContainer = try encrypt(BackupInventoryMapper.encodeFrames(englishSnapshots))
                let backToChinese = try BackupInventoryMapper.decodeFrames(
                    BackupContainerCodec.decrypt(
                        container: enContainer,
                        password: BackupPassword(importing: password)))
                let reverse = try Fixture.Store(inMemory: false)
                do {
                    try await reverse.writer.transaction { context in
                        _ = try CandidateGenerationBuilder.apply(backToChinese, in: context)
                    }
                    let reverseInventory = try await collect(reverse)
                    XCTAssertEqual(try canonicalCatalog(reverseInventory), try canonicalCatalog(original))
                    XCTAssertEqual(Set(reverseInventory.claims), Set(original.claims))
                    XCTAssertEqual(reverseInventory.claims.count, original.claims.count)
                    let chinese = names(reverseInventory, locale: zh, aliases: aliases)
                    XCTAssertTrue(chinese.contains(Fixture.builtInName))
                    XCTAssertTrue(chinese.contains(Fixture.customExerciseName))
                    XCTAssertTrue(chinese.contains("Fictional Coach Alias"))
                    let raw = reverseInventory.sessions.flatMap { $0.session.exercises }
                        .filter { $0.sourceID?.rawValue == Fixture.builtInID }
                    XCTAssertFalse(raw.isEmpty)
                    XCTAssertTrue(raw.allSatisfy { $0.displayNameSnapshot.value == "Barbell Incline Bench Press" })
                    try await reverse.controller.shutdownForTesting()
                } catch {
                    try await reverse.controller.shutdownForTesting()
                    throw error
                }
                try await destination.controller.shutdownForTesting()
            } catch {
                try await destination.controller.shutdownForTesting()
                throw error
            }
            try await source.controller.shutdownForTesting()
        } catch {
            try await source.controller.shutdownForTesting()
            throw error
        }
    }

    func testFCPAExportKeepsCanonicalTaxonomyAfterEnglishDisplayAndRoundTripsIntoViewer() async throws {
        let store = try Fixture.Store(inMemory: false)
        do {
            try await Fixture.seed(store)
            let source = try await Fixture.readSource(store)
            let selection = ArchiveModuleSelection(availability: source.availability)
            let zhSnapshot = try ArchiveExportPolicy.makeSnapshot(
                source: source, selection: selection,
                identity: Fixture.identity, now: Fixture.now)
            let zhPayload = try ArchiveFileCodec.encodePayload(zhSnapshot).plaintext
            for exercise in zhSnapshot.exercises where exercise.kind == .builtIn {
                let name = try XCTUnwrap(exercise.info?.name)
                XCTAssertFalse(ExerciseDisplayNameResolver.archiveName(name, locale: en).isEmpty)
                let info = try XCTUnwrap(exercise.info)
                XCTAssertTrue(info.primaryMuscles.allSatisfy { ExerciseCatalogBrowse.muscleGroupOrder.contains($0) })
                XCTAssertTrue(info.secondaryMuscles.allSatisfy { ExerciseCatalogBrowse.muscleGroupOrder.contains($0) })
                XCTAssertTrue(ExerciseCatalogBrowse.equipmentClassOrder.contains(info.equipment))
                XCTAssertEqual(EquipmentClass(catalogLabel: info.equipment)?.canonicalLabel, info.equipment)
            }
            let enSource = try await Fixture.readSource(store)
            let enSnapshot = try ArchiveExportPolicy.makeSnapshot(
                source: enSource,
                selection: ArchiveModuleSelection(availability: enSource.availability), identity: Fixture.identity,
                now: Fixture.now)
            XCTAssertEqual(try ArchiveFileCodec.encodePayload(enSnapshot).plaintext, zhPayload)
            let file = try ArchiveFileCodec.encode(snapshot: enSnapshot, password: ArchivePassword(creating: password))
            let decoded = try ArchiveFileCodec.decode(file: file, password: ArchivePassword(importing: password))
            XCTAssertEqual(try ArchiveFileCodec.encodePayload(decoded).plaintext, zhPayload)
            XCTAssertEqual(decoded.exercises, zhSnapshot.exercises)
            let content = ArchiveViewerContent(snapshot: decoded)
            let matches = try content.exercises(nameQuery: "Barbell Incline Bench Press")
            XCTAssertEqual(matches.count, 1)
            XCTAssertEqual(
                ExerciseDisplayNameResolver.archiveName(try XCTUnwrap(matches.first?.info?.name), locale: zh),
                Fixture.builtInName)
            let custom = try XCTUnwrap(decoded.exercises.first { $0.kind == .custom })
            XCTAssertEqual(custom.info?.name, Fixture.customExerciseName)
            XCTAssertEqual(custom.info?.equipment, "其他")
            for oneOff in decoded.exercises where oneOff.kind == .oneOff {
                XCTAssertEqual(oneOff.info?.equipment, "其他")
            }
            let afterDisplay = try await collect(store)
            XCTAssertEqual(afterDisplay.catalog.filter { $0.kind == .builtIn }.count, 542)
            try await store.controller.shutdownForTesting()
        } catch {
            try await store.controller.shutdownForTesting()
            throw error
        }
    }

    func testAndroidFCBKGoldensRestoreIntoSQLiteAndRetainEveryFieldInBothDisplayLocales() async throws {
        let repo = URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent()
            .deletingLastPathComponent().deletingLastPathComponent()
        let root = repo.appendingPathComponent("shared/contracts")
        let manifest = try XCTUnwrap(
            JSONSerialization.jsonObject(with: Data(contentsOf: root.appendingPathComponent("manifest-android.json")))
                as? [String: Any])
        let entries = try XCTUnwrap(manifest["vectors"] as? [[String: Any]])
            .filter { $0["iosAdapter"] as? String == "s4.fcbk" }
        XCTAssertEqual(entries.count, 2)
        let params = try XCTUnwrap(
            JSONSerialization.jsonObject(with: Data(contentsOf: root.appendingPathComponent("fcbk/params.json")))
                as? [String: Any])
        for entry in entries {
            let path = root.appendingPathComponent(try XCTUnwrap(entry["path"] as? String)).standardizedFileURL
            XCTAssertTrue(path.path.hasPrefix(root.path + "/fcbk/android/"))
            let bytes = try Data(contentsOf: path)
            let passphrase = try XCTUnwrap(params[XCTUnwrap(entry["passwordKey"] as? String)] as? String)
            let plaintext = try BackupContainerCodec.decrypt(
                container: bytes, password: BackupPassword(importing: passphrase))
            let inventory = try BackupInventoryMapper.decodeFrames(plaintext)
            for locale in [zh, en] {
                let store = try Fixture.Store(inMemory: false)
                do {
                    try await store.writer.transaction { context in
                        _ = try CandidateGenerationBuilder.apply(inventory, in: context)
                    }
                    let restored = try await collect(store)
                    try assertSameFrames(plaintext, BackupInventoryMapper.encodeFrames(restored))
                    XCTAssertEqual(names(restored, locale: locale, aliases: [:]), ["fictional-data 虚构动作甲"])
                    XCTAssertEqual(restored.catalog.first?.canonicalName.value, "fictional-data 虚构动作甲")
                    try await store.controller.shutdownForTesting()
                } catch {
                    try await store.controller.shutdownForTesting()
                    throw error
                }
            }
        }
    }

    func testLegacyBackupWithPreexistingEnglishCustomNameCollisionStillRestores() async throws {
        let source = try Fixture.Store(inMemory: false)
        let destination = try Fixture.Store(inMemory: false)
        do {
            try await Fixture.seed(source)
            var inventory = try await collect(source)
            let index = try XCTUnwrap(inventory.catalog.firstIndex { $0.kind == .custom })
            let custom = inventory.catalog[index]
            inventory.catalog[index] = try custom.updatingCustom(
                canonicalName: "Barbell Bench Press",
                recordMode: custom.recordMode, now: Fixture.now)
            inventory.claims.removeAll { $0.ownerID == custom.id }
            inventory.claims.append(
                try ExerciseNameClaim(
                    normalizedName: "Barbell Bench Press", ownerKind: .custom,
                    ownerID: custom.id, scope: .activeCatalog))
            // A frozen older backup can contain a name that the new create/rename guard now reserves.
            let plaintext = try BackupInventoryMapper.encodeFrames(inventory)
            let file = try encrypt(plaintext)
            let decoded = try BackupInventoryMapper.decodeFrames(
                BackupContainerCodec.decrypt(
                    container: file,
                    password: BackupPassword(importing: password)))
            try await destination.writer.transaction { context in
                _ = try CandidateGenerationBuilder.apply(decoded, in: context)
            }
            let restored = try await collect(destination)
            XCTAssertEqual(restored.catalog.first { $0.id == custom.id }?.canonicalName.value, "Barbell Bench Press")
            XCTAssertTrue(
                restored.claims.contains { $0.ownerID == custom.id && $0.normalizedName == "Barbell Bench Press" })
            try await source.controller.shutdownForTesting()
            try await destination.controller.shutdownForTesting()
        } catch {
            try await source.controller.shutdownForTesting()
            try await destination.controller.shutdownForTesting()
            throw error
        }
    }

    private func canonicalCatalog(_ inventory: BackupInventory) throws -> [String: Data] {
        try Dictionary(
            uniqueKeysWithValues: inventory.catalog.map { ($0.id.rawValue, try BackupJSONCodec.canonical($0)) })
    }

    /// Compare all bytes of every record and its multiplicity; SQLite row order is not part of the contract.
    private func assertSameFrames(_ expected: Data, _ actual: Data, file: StaticString = #filePath, line: UInt = #line)
        throws
    {
        func records(_ payload: Data) throws -> [UInt8: [Data: Int]] {
            var result: [UInt8: [Data: Int]] = [:]
            var offset = 0
            while offset < payload.count {
                guard offset + 5 <= payload.count else { throw BackupError.invalidState }
                let section = payload[offset]
                let length = payload[(offset + 1)..<(offset + 5)].reduce(UInt32(0)) { ($0 << 8) | UInt32($1) }
                let end = offset + 5 + Int(length)
                guard end <= payload.count else { throw BackupError.invalidState }
                result[section, default: [:]][payload.subdata(in: (offset + 5)..<end), default: 0] += 1
                offset = end
            }
            return result
        }
        let lhs = try records(expected)
        let rhs = try records(actual)
        XCTAssertEqual(Set(lhs.keys), Set(rhs.keys), file: file, line: line)
        for section in lhs.keys {
            var differences: [String] = []
            if section == BackupFrameSection.session.rawValue, lhs[section] != rhs[section] {
                for (side, records) in [("expected", lhs[section]), ("actual", rhs[section])] {
                    for (record, count) in records ?? [:] {
                        let json = try XCTUnwrap(JSONSerialization.jsonObject(with: record) as? [String: Any])
                        let session = try XCTUnwrap(json["session"] as? [String: Any])
                        differences.append(
                            "\(side) session \(session["id"] ?? "?") count=\(count) "
                                + "trainingFocus=\(session["trainingFocus"] ?? "missing")")
                    }
                }
            }
            XCTAssertTrue(
                lhs[section] == rhs[section],
                "Every field and record count must match in section \(section). \(differences.sorted())",
                file: file, line: line)
        }
    }

    private func collect(_ store: Fixture.Store) async throws -> BackupInventory {
        try await store.writer.read { context in try BackupInventoryMapper.collect(in: context) }
    }

    private func names(_ inventory: BackupInventory, locale: Locale, aliases: [StableExerciseID: String]) -> [String] {
        inventory.sessions.flatMap { $0.session.exercises }.map { exercise in
            ExerciseDisplayNameResolver.resolve(
                alias: exercise.sourceID.flatMap { aliases[$0] },
                sourceKind: exercise.sourceKind, sourceID: exercise.sourceID,
                snapshot: exercise.displayNameSnapshot.value, locale: locale)
        }
    }

    private func encrypt(_ plaintext: Data) throws -> Data {
        let size = plaintext[1..<5].reduce(UInt32(0)) { ($0 << 8) | UInt32($1) }
        let manifest = try XCTUnwrap(
            JSONSerialization.jsonObject(with: plaintext.subdata(in: 5..<(5 + Int(size)))) as? [String: Any])
        return try BackupContainerCodec.encrypt(
            plaintext: plaintext, password: BackupPassword(creating: password),
            recordCount: XCTUnwrap(manifest["recordCount"] as? UInt64), random: SecureRandomGenerator())
    }

    private func replacingBuiltInSnapshot(in inventory: BackupInventory, sourceID: String, name: String) throws
        -> BackupInventory
    {
        var result = inventory
        result.sessions = try inventory.sessions.map { record in
            var json = try XCTUnwrap(
                JSONSerialization.jsonObject(with: BackupJSONCodec.canonical(record)) as? [String: Any])
            var session = try XCTUnwrap(json["session"] as? [String: Any])
            var exercises = try XCTUnwrap(session["exercises"] as? [[String: Any]])
            for index in exercises.indices where exercises[index]["sourceID"] as? String == sourceID {
                exercises[index]["displayNameSnapshot"] = name
            }
            session["exercises"] = exercises
            json["session"] = session
            return try BackupJSONCodec.decode(
                BackupSessionRecord.self, from: JSONSerialization.data(withJSONObject: json))
        }
        return result
    }
}

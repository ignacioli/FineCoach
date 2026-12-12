import CryptoKit
import Foundation
import XCTest

@testable import FineCoach

// fictional-data: bundled public catalog and invented names only.
final class ExerciseLocalizationTests: XCTestCase {
    static let zh = Locale(identifier: "zh-Hans")
    static let en = Locale(identifier: "en_US")
    static var repo: URL {
        URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent()
            .deletingLastPathComponent().deletingLastPathComponent()
    }

    static func languageBundle(_ language: String) throws -> Bundle {
        let app = Bundle(for: PersistenceController.self)
        return try XCTUnwrap(Bundle(path: XCTUnwrap(app.path(forResource: language, ofType: "lproj"))))
    }

    private func catalog() throws -> PlaceholderExerciseCatalog {
        try PlaceholderExerciseCatalogLoader.loadFromBundle(Bundle(for: PersistenceController.self))
    }

    private func row(_ name: String) throws -> PlaceholderCatalogExercise {
        try XCTUnwrap(catalog().exercises.first { $0.canonicalName == name })
    }

    func testCatalogIDsVersionsLanguagesAndEnglishUniquenessMatchProvenance() throws {
        let catalog = try catalog()
        let bundle = Bundle(for: PersistenceController.self)
        let names = try PlaceholderExerciseCatalogLoader.localizedNames(catalog: catalog, bundle: bundle)
        XCTAssertEqual(catalog.exercises.count, 542)
        XCTAssertEqual(names.count, 542)
        XCTAssertEqual(Set(names.keys), Set(catalog.exercises.map(\.id)))
        XCTAssertEqual(Set(catalog.exercises.map(\.provenanceRef)), Set(catalog.provenance.records.map(\.recordID)))
        XCTAssertEqual(catalog.metadataVersion, catalog.provenance.contentVersion)
        let active = catalog.exercises.filter { $0.retired != true }
        XCTAssertEqual(active.count, 541)
        XCTAssertEqual(catalog.exercises.filter { $0.retired == true }.count, 1)
        XCTAssertEqual(Set(active.compactMap { names[$0.id].map(ExerciseDisplayNameResolver.conflictKey) }).count, 541)
        XCTAssertEqual(Set(names.values).count, 542)
        for name in names.values {
            XCTAssertEqual(try NormalizedName(name).value, name)
            XCTAssertFalse(name.isEmpty)
            XCTAssertLessThanOrEqual(name.utf8.count, 64 * 1024)
        }
        XCTAssertFalse(try XCTUnwrap(names[XCTUnwrap(catalog.exercises.first { $0.retired == true }).id]).isEmpty)
    }

    func testAssetsHaveIdenticalSHA256AndOriginalEnglishDuplicatesAreDisambiguated() throws {
        let ios = Self.repo.appendingPathComponent(
            "ios/FineCoachApp/Resources/ExerciseCatalog/exercise-localizations.json")
        let android = Self.repo.appendingPathComponent(
            "android/app/src/main/assets/exercises/exercise-localizations.json")
        let iosBytes = try Data(contentsOf: ios)
        let androidBytes = try Data(contentsOf: android)
        XCTAssertEqual(SHA256.hash(data: iosBytes), SHA256.hash(data: androidBytes))
        XCTAssertEqual(iosBytes, androidBytes)
        let catalog = try catalog()
        let metadata = PlaceholderExerciseCatalogLoader.localizedMetadata()
        let duplicates = Dictionary(grouping: catalog.exercises, by: { $0.sourceEnglishName ?? "" })
            .filter { !$0.key.isEmpty && $0.value.count > 1 }
        XCTAssertEqual(duplicates.count, 63)
        for group in duplicates.values {
            let translations = try group.map { try XCTUnwrap(metadata[$0.id]).englishName }
            XCTAssertEqual(Set(translations.map(ExerciseDisplayNameResolver.conflictKey)).count, group.count)
            XCTAssertTrue(translations.allSatisfy { $0.range(of: #"#\d+$"#, options: .regularExpression) == nil })
        }
        let incline = try row("杠铃上斜卧推")
        XCTAssertEqual(metadata[incline.id]?.englishName, "Barbell Incline Bench Press")
        XCTAssertEqual(metadata[incline.id]?.sourceEnglishName, "Incline Bench Press - Barbell")
    }

    func testInvalidLocalizationAssetsFailClosed() throws {
        let catalog = try catalog()
        let url = Self.repo.appendingPathComponent(
            "ios/FineCoachApp/Resources/ExerciseCatalog/exercise-localizations.json")
        let original = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any])
        let entries = try XCTUnwrap(original["entries"] as? [[String: Any]])
        let activeIDs = Set(catalog.exercises.filter { $0.retired != true }.map(\.id))
        let activeIndices = entries.indices.filter { activeIDs.contains(entries[$0]["id"] as? String ?? "") }
        let first = try XCTUnwrap(activeIndices.first)
        let second = try XCTUnwrap(activeIndices.dropFirst().first)
        var mutations: [[String: Any]] = []
        var root = original
        root["metadataVersion"] = "fictional-invalid-version"
        mutations.append(root)
        root = original
        root["locales"] = ["zh-Hans"]
        mutations.append(root)
        root = original
        root["entries"] = Array(entries.dropLast())
        mutations.append(root)
        for field in ["id", "en"] {
            var rows = entries
            rows[first].removeValue(forKey: field)
            root = original
            root["entries"] = rows
            mutations.append(root)
        }
        for bad in ["", "  ", " padded ", "Cafe\u{0301}", String(repeating: "x", count: 65_537)] {
            var rows = entries
            rows[first]["en"] = bad
            root = original
            root["entries"] = rows
            mutations.append(root)
        }
        var rows = entries
        rows[first]["id"] = entries[second]["id"]
        root = original
        root["entries"] = rows
        mutations.append(root)
        rows = entries
        rows[first]["id"] = UUID().uuidString
        root = original
        root["entries"] = rows
        mutations.append(root)
        rows = entries
        rows[first]["en"] = (try XCTUnwrap(entries[second]["en"] as? String)).uppercased()
        root = original
        root["entries"] = rows
        mutations.append(root)
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".bundle")
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: directory) }
        try Data(
            "<?xml version=\"1.0\"?><plist version=\"1.0\"><dict><key>CFBundleIdentifier</key><string>fictional.localization.tests</string></dict></plist>"
                .utf8
        )
        .write(to: directory.appendingPathComponent("Info.plist"))
        let bundle = try XCTUnwrap(Bundle(path: directory.path))
        for (index, mutation) in mutations.enumerated() {
            try JSONSerialization.data(withJSONObject: mutation).write(
                to: directory.appendingPathComponent("exercise-localizations.json"))
            XCTAssertThrowsError(
                try PlaceholderExerciseCatalogLoader.localizedNames(catalog: catalog, bundle: bundle),
                "Invalid mutation \(index)")
        }
    }

    func testDisplayNamePriorityFallbackAndUnsupportedLocale() throws {
        let bench = try row("杠铃平板卧推")
        let id = try StableExerciseID(bench.id)
        for (locale, expected) in [
            (Self.zh, bench.canonicalName), (Self.en, "Barbell Bench Press"),
            (Locale(identifier: "fr_FR"), "Barbell Bench Press"),
        ] {
            XCTAssertEqual(
                ExerciseDisplayNameResolver.resolve(
                    sourceKind: .builtIn, sourceID: id,
                    snapshot: bench.canonicalName, locale: locale), expected)
            XCTAssertEqual(
                ExerciseDisplayNameResolver.resolve(
                    alias: " Coach Alias ", sourceKind: .builtIn,
                    sourceID: id, snapshot: bench.canonicalName, locale: locale), "Coach Alias")
            for kind in [ExerciseSourceKind.custom, .sessionOnly] {
                XCTAssertEqual(
                    ExerciseDisplayNameResolver.resolve(
                        sourceKind: kind, sourceID: id,
                        snapshot: "虚构自定义动作", locale: locale), "虚构自定义动作")
            }
            XCTAssertEqual(
                ExerciseDisplayNameResolver.resolve(
                    alias: "Ignored", sourceKind: .sessionOnly,
                    sourceID: id, snapshot: "Fictional One-Off", locale: locale), "Fictional One-Off")
            XCTAssertEqual(
                ExerciseDisplayNameResolver.resolve(
                    sourceKind: .builtIn,
                    sourceID: try StableExerciseID("fictional.unknown"), snapshot: "Historical Name", locale: locale),
                "Historical Name")
            XCTAssertEqual(
                ExerciseDisplayNameResolver.resolve(
                    sourceKind: .builtIn, sourceID: nil,
                    snapshot: "Historical Name", locale: locale), "Historical Name")
        }
        XCTAssertEqual(
            ExerciseDisplayNameResolver.resolve(
                sourceKind: nil, sourceID: id,
                snapshot: bench.canonicalName, locale: Self.en), "Barbell Bench Press")
        XCTAssertEqual(
            ExerciseDisplayNameResolver.resolve(
                alias: "  ", sourceKind: .builtIn, sourceID: id,
                snapshot: bench.canonicalName, locale: Self.en), "Barbell Bench Press")
    }

    func testEnglishSnapshotsReturnToChineseAndHistoricalChineseNamesRemain() throws {
        let hip = try row("器械髋外展")
        let id = try StableExerciseID(hip.id)
        let meta = try XCTUnwrap(PlaceholderExerciseCatalogLoader.localizedMetadata()[hip.id])
        for snapshot in [meta.englishName, meta.sourceEnglishName, ""] {
            XCTAssertEqual(
                ExerciseDisplayNameResolver.resolve(
                    sourceKind: .builtIn, sourceID: id,
                    snapshot: snapshot, locale: Self.zh), hip.canonicalName)
        }
        XCTAssertEqual(
            ExerciseDisplayNameResolver.resolve(
                sourceKind: .builtIn, sourceID: id,
                snapshot: "髋外展", locale: Self.zh), "髋外展")
        XCTAssertEqual(
            ExerciseDisplayNameResolver.resolve(
                sourceKind: .builtIn, sourceID: id,
                snapshot: "髋外展", locale: Self.en), meta.englishName)
    }

    func testNormalizationDistinguishesConflictAndSearchRules() throws {
        XCTAssertEqual(ExerciseDisplayNameResolver.conflictKey(" \nBARBELL BENCH PRESS\t"), "barbell bench press")
        XCTAssertEqual(ExerciseDisplayNameResolver.conflictKey("Cafe\u{0301}"), "café")
        XCTAssertNotEqual(ExerciseDisplayNameResolver.conflictKey("Café"), "cafe")
        XCTAssertNotEqual(ExerciseDisplayNameResolver.conflictKey("ＡＢＣ"), "abc")
        XCTAssertNotEqual(ExerciseDisplayNameResolver.conflictKey("A  B"), "a b")
        XCTAssertEqual(ExerciseDisplayNameResolver.fold("Ba\u{0301}rbell Be\u{0302}nch"), "barbell bench")
        XCTAssertEqual(try NormalizedName(" Cafe\u{0301} ").value, "Café")
        XCTAssertEqual(ExercisePinyinSearch.normalizedQuery(" G L P B W T "), "glpbwt")
    }

    func testBodyPartAndEquipmentLabelsUseExplicitChineseAndEnglishBundles() throws {
        let zhBundle = try Self.languageBundle("zh-Hans")
        let enBundle = try Self.languageBundle("en")
        let parts = ["Chest", "Shoulders", "Back", "Thighs", "Calves", "Arms", "Glutes", "Core"]
        let equipment = [
            "Barbell", "Dumbbell", "Machine", "Smith Machine", "Cable", "Hack Squat", "Kettlebell",
            "Bodyweight", "Plate-Loaded", "Resistance Band", "Suspension", "Pull-Up Bar", "Other",
        ]
        for (part, expected) in zip(BodyPart.allCases, parts) {
            XCTAssertEqual(part.displayName, part.canonicalLabel)
            XCTAssertEqual(part.englishName, expected)
            XCTAssertEqual(part.displayName(bundle: zhBundle), part.canonicalLabel)
            XCTAssertEqual(part.displayName(bundle: enBundle), expected)
        }
        for (item, expected) in zip(EquipmentClass.allCases, equipment) {
            XCTAssertEqual(item.displayName, item.canonicalLabel)
            XCTAssertEqual(item.englishName, expected)
            XCTAssertEqual(item.displayName(bundle: zhBundle), item.canonicalLabel)
            XCTAssertEqual(item.displayName(bundle: enBundle), expected)
        }
    }

    func testSameSourceAcrossLanguagesDoesNotBecomeTwoComparisonExercises() throws {
        let bench = try row("杠铃平板卧推")
        let a = try Self.completed(name: bench.canonicalName, sourceID: bench.id, ordinal: 1)
        let b = try Self.completed(name: "Barbell Bench Press", sourceID: bench.id, ordinal: 2)
        guard case .compatible(let detail) = Comparison.compareSessions(a, b) else {
            return XCTFail("Expected compatible")
        }
        XCTAssertTrue(detail.exercisesOnlyInA.isEmpty)
        XCTAssertTrue(detail.exercisesOnlyInB.isEmpty)
        XCTAssertEqual(HistoryPresentation.sharedExercises(a, b).count, 1)
        XCTAssertEqual(HistoryPresentation.sharedExercises(a, b).first?.name, bench.canonicalName)
    }

    static func completed(name: String, sourceID: String, ordinal: Int, weight: String = "80") throws
        -> CompletedSession
    {
        let sid = StableUUID(UUID())
        let eid = StableUUID(UUID())
        let date = Date(timeIntervalSince1970: 1_791_532_800 + Double(ordinal * 86_400))
        let set = TrainingSet(
            id: StableUUID(UUID()), sessionExerciseID: eid, orderIndex: 0, state: .completed,
            recordMode: .weightReps, weightValue: try DecimalValue(weight), repetitionCount: try DecimalValue("8"),
            durationSeconds: nil, unit: .kilograms, side: .none, leftValue: nil, rightValue: nil,
            createdAtUTC: date, updatedAtUTC: date, completedAtUTC: date)
        let exercise = SessionExercise(
            id: eid, sessionID: sid, orderIndex: 0, sourceKind: .builtIn,
            sourceID: try StableExerciseID(sourceID), displayNameSnapshot: try NormalizedName(name),
            recordModeSnapshot: .weightReps, actionPrivateNote: nil, sets: [set])
        return CompletedSession(
            id: sid, studentID: StableUUID(UUID(uuidString: "10000000-0000-4000-8000-000000000001")!),
            studentDisplayName: try NormalizedName("Fictional Student"), startedAtUTC: date.addingTimeInterval(-1_800),
            completedAtUTC: date, trainingFocus: [.chest],
            notes: SessionNotes(
                privateCoachNote: nil,
                studentFacingSummary: nil, actionPrivateNotes: [:]), exercises: [exercise],
            statistics: SessionStatistics(
                completedSetCount: 1, displayedDurationSeconds: try DecimalValue("1800"),
                ordinaryTrainingVolume: try DecimalValue("640")), revision: 1, latestReport: nil)
    }

    func testSavedSnapshotsResolveAcrossTemplateHistoryGainsAndShare() throws {
        let bench = try row("杠铃平板卧推")
        let older = try Self.completed(name: bench.canonicalName, sourceID: bench.id, ordinal: 1)
        let current = try Self.completed(name: bench.canonicalName, sourceID: bench.id, ordinal: 2, weight: "90")
        let id = try StableExerciseID(bench.id)
        let aliases = [id: "Coach Flat Bench"]
        let gains = SessionGains(current: current, history: [older], aliases: aliases)
        let report = try ShareReportPolicy.makeDTO(from: current, gains: gains, aliases: aliases)
        XCTAssertEqual(report.exercises.map(\.displayName), ["Coach Flat Bench"])
        XCTAssertEqual(report.gainRows.map(\.displayName), ["Coach Flat Bench"])
        XCTAssertEqual(report.personalBests.map(\.displayName), ["Coach Flat Bench"])
        XCTAssertEqual(current.exercises.first?.displayNameSnapshot.value, bench.canonicalName)
        let template = TemplateExercise(
            id: StableUUID(UUID()), templateID: StableUUID(UUID()), sectionID: nil,
            orderIndex: 0, sourceKind: .builtIn, sourceID: id,
            displayNameSnapshot: try NormalizedName("Barbell Bench Press"),
            recordModeSnapshot: .weightReps, plannedSets: [])
        XCTAssertEqual(template.localizedDisplayName, bench.canonicalName)
        XCTAssertEqual(template.localizedDisplayName(alias: aliases[id]), "Coach Flat Bench")
        for locale in [Self.zh, Self.en] {
            XCTAssertEqual(
                ExerciseDisplayNameResolver.resolve(
                    alias: aliases[id], sourceKind: .builtIn,
                    sourceID: id, snapshot: bench.canonicalName, locale: locale), "Coach Flat Bench")
        }
        XCTAssertEqual(
            HistoryPresentation.sharedExercises(older, current, aliases: aliases).first?.name, "Coach Flat Bench")
    }
}

import CryptoKit
import Foundation
import XCTest

@testable import FineCoach

// fictional-data: public Android vectors and synthetic archive entries only.
final class CrossLanguageInteropTests: XCTestCase {
    private let zh = ExerciseLocalizationTests.zh
    private let en = ExerciseLocalizationTests.en

    func testTrainingFocusEncodingUsesDeclarationOrderForBackupAndArchiveEntities() throws {
        let members: [BodyPart] = [.arms, .chest, .back]
        let expectedOrder = BodyPart.allCases.filter { members.contains($0) }.map(\.rawValue)
        let id = ArchiveExportFixtures.session1ID
        let now = ArchiveExportFixtures.now
        let day = try LocalDate(year: 2026, month: 9, day: 1)
        var baseline: [Data]?

        func encode<T: Encodable>(_ value: T) throws -> Data {
            let bytes = try BackupJSONCodec.canonical(value)
            let json = try XCTUnwrap(JSONSerialization.jsonObject(with: bytes) as? [String: Any])
            XCTAssertEqual(json["trainingFocus"] as? [String], expectedOrder)
            return bytes
        }

        for iteration in 0..<24 {
            var focus = Set<BodyPart>()
            for offset in members.indices {
                focus.insert(members[(iteration + offset) % members.count])
            }
            let session = Session.start(
                id: id, studentID: ArchiveExportFixtures.studentID, trainingFocus: focus, now: now)
            let appointment = try Appointment(
                id: id, studentID: ArchiveExportFixtures.studentID, seriesID: nil,
                date: day, startTime: LocalTime(hour: 9, minute: 0), trainingFocus: focus,
                createdAtUTC: now, updatedAtUTC: now)
            let template = try TrainingTemplate(
                id: id, name: "fictional-data template", trainingFocus: focus, createdAtUTC: now, updatedAtUTC: now)
            let archive = ArchiveSession(
                key: "s1", localDate: day, completedAtUTC: now, durationMinutes: 60,
                trainingFocus: focus, sections: [])
            let bytes = try [encode(session), encode(appointment), encode(template), encode(archive)]
            if let baseline {
                XCTAssertEqual(bytes, baseline)
            } else {
                baseline = bytes
            }
        }
    }

    func testEveryTaxonomyLabelMapsToSameEnumIconAndLocalizedViewerMetadata() throws {
        let zhBundle = try ExerciseLocalizationTests.languageBundle("zh-Hans")
        let enBundle = try ExerciseLocalizationTests.languageBundle("en")
        for part in BodyPart.allCases {
            for raw in [part.canonicalLabel, part.englishName, part.rawValue, " \(part.englishName.uppercased()) "] {
                XCTAssertEqual(BodyPart(catalogMuscleGroup: raw), part)
                XCTAssertEqual(ExerciseBodyParts(catalogPrimary: raw).primary, part)
                XCTAssertEqual(
                    FCEquipmentIcon.icon(equipmentClass: "Machine", primaryMuscleGroup: raw),
                    FCEquipmentIcon.icon(equipmentClass: "固定器械", primaryMuscleGroup: part.canonicalLabel))
                let entry = entry(primary: [raw], secondary: ["Arms"], equipment: "Barbell")
                XCTAssertEqual(
                    ArchiveViewerPresentation.exerciseMeta(entry, bundle: enBundle),
                    "Primary: \(part.englishName) · Secondary: Arms · Barbell")
                XCTAssertEqual(
                    ArchiveViewerPresentation.exerciseMeta(entry, bundle: zhBundle),
                    "主：\(part.canonicalLabel) · 次：臂 · 杠铃")
            }
        }
        for equipment in EquipmentClass.allCases {
            for raw in [equipment.canonicalLabel, equipment.englishName, equipment.rawValue] {
                XCTAssertEqual(EquipmentClass(catalogLabel: raw), equipment)
                XCTAssertEqual(
                    FCEquipmentIcon.icon(equipmentClass: raw, primaryMuscleGroup: "chest"),
                    FCEquipmentIcon.icon(equipmentClass: equipment.canonicalLabel, primaryMuscleGroup: "胸"))
                XCTAssertEqual(
                    ArchiveViewerPresentation.exerciseMeta(entry(primary: [], equipment: raw), bundle: enBundle),
                    equipment.englishName)
                XCTAssertEqual(
                    ArchiveViewerPresentation.exerciseMeta(entry(primary: [], equipment: raw), bundle: zhBundle),
                    equipment.canonicalLabel)
            }
        }
        XCTAssertEqual(ArchiveExportPolicy.unknownEquipment, "其他")
        XCTAssertNil(FCEquipmentIcon.icon(equipmentClass: "Other", primaryMuscleGroup: "chest"))
        XCTAssertNil(EquipmentClass(catalogLabel: "Fictional Unknown Equipment"))
        XCTAssertEqual(
            ArchiveViewerPresentation.exerciseMeta(
                entry(primary: [], equipment: "Fictional Unknown Equipment"),
                bundle: enBundle), "Fictional Unknown Equipment")
    }

    func testViewerNamesResolveBothDirectionsAndPreserveAliasesCustomAndOneOff() throws {
        for raw in ["杠铃平板卧推", "Barbell Bench Press", " barbell bench press "] {
            let item = entry(primary: ["胸"], equipment: "杠铃", name: raw)
            XCTAssertEqual(ArchiveViewerPresentation.exerciseName(item, locale: en), "Barbell Bench Press")
            XCTAssertEqual(ArchiveViewerPresentation.exerciseName(item, locale: zh), "杠铃平板卧推")
        }
        for kind in [ArchiveExerciseKind.builtIn, .custom, .oneOff] {
            let item = entry(primary: [], equipment: "其他", name: "虚构教练别名", kind: kind)
            for locale in [zh, en] {
                XCTAssertEqual(ArchiveViewerPresentation.exerciseName(item, locale: locale), "虚构教练别名")
            }
        }
        for kind in [ArchiveExerciseKind.custom, .oneOff] {
            XCTAssertEqual(
                ArchiveViewerPresentation.exerciseName(
                    entry(
                        primary: [], equipment: "其他",
                        name: "杠铃平板卧推", kind: kind), locale: en), "杠铃平板卧推")
        }
        let missing = ArchiveExerciseEntry(
            key: "e1", placeholderNumber: 7, kind: .builtIn, isAssisted: false, info: nil)
        XCTAssertEqual(
            ArchiveViewerPresentation.exerciseName(
                missing, locale: en,
                bundle: try ExerciseLocalizationTests.languageBundle("en")), "Exercise 7")
    }

    func testViewerSearchAndBodySummaryAgreeAcrossChineseEnglishAndWireTaxonomy() throws {
        let base = ArchiveFixtures.fullSnapshot()
        for (name, primary, secondary, equipment) in [
            ("杠铃平板卧推", "胸", "臂", "杠铃"),
            ("Barbell Bench Press", "Chest", "Arms", "Barbell"),
            ("杠铃平板卧推", "chest", "arms", "barbell"),
        ] {
            let first = ArchiveExercise(
                key: "e1", placeholderNumber: 1, kind: .builtIn, isAssisted: false,
                info: ArchiveExerciseInfo(
                    name: name, primaryMuscles: [primary, "Shoulders"],
                    secondaryMuscles: [secondary], equipment: equipment))
            let snapshot = ArchiveSnapshot(
                manifest: base.manifest, student: base.student,
                exercises: [first] + base.exercises.dropFirst(), sessions: base.sessions, summaries: base.summaries,
                bodyMetrics: base.bodyMetrics, bodyMeasurements: base.bodyMeasurements, attribution: base.attribution)
            let content = ArchiveViewerContent(snapshot: snapshot)
            for query in ["杠铃平板卧推", "Barbell Bench", "BARBELL BENCH"] {
                XCTAssertEqual(try content.exercises(nameQuery: query).map(\.key), ["e1"])
                XCTAssertFalse(try content.sessions(matching: ArchiveSessionFilter(exerciseNameQuery: query)).isEmpty)
            }
            let diagram = ExerciseBodyParts(
                catalogPrimary: first.info?.primaryMuscles.first,
                catalogSecondary: first.info?.secondaryMuscles ?? [])
            XCTAssertEqual(diagram.primary, .chest)
            XCTAssertEqual(diagram.secondary, [.arms])
        }
    }

    func testLocalizedFileNamesContainOnlyGenericPrefixAndTime() throws {
        let zone = try XCTUnwrap(TimeZone(identifier: "Asia/Shanghai"))
        let zhName = ArchiveExportPolicy.fileName(
            snapshotAtUTC: Date(timeIntervalSince1970: 1_791_532_800),
            timeZone: zone, bundle: try ExerciseLocalizationTests.languageBundle("zh-Hans"))
        let enName = ArchiveExportPolicy.fileName(
            snapshotAtUTC: Date(timeIntervalSince1970: 1_791_532_800),
            timeZone: zone, bundle: try ExerciseLocalizationTests.languageBundle("en"))
        XCTAssertEqual(zhName, "FineCoach-档案-20261009-1600.fcarchive")
        XCTAssertEqual(enName, "FineCoach-Archive-20261009-1600.fcarchive")
        // Lease cleanup is already exercised by the platform file-flow tests; names here are its production inputs.
        XCTAssertFalse(zhName.contains(ArchiveExportFixtures.studentName))
        XCTAssertFalse(enName.contains(ArchiveExportFixtures.studentName))
    }

    func testAndroidFCBKGoldensDecodeIdenticallyAndCustomNamesStayVerbatimInBothLocales() throws {
        for vector in try vectors("fcbk") {
            let plaintext = try BackupContainerCodec.decrypt(
                container: vector.bytes,
                password: BackupPassword(importing: vector.password))
            XCTAssertEqual(plaintext, vector.expected)
            let inventory = try BackupInventoryMapper.decodeFrames(plaintext)
            XCTAssertEqual(inventory.catalog.count, 1)
            XCTAssertEqual(try BackupInventoryMapper.encodeFrames(inventory), vector.expected)
            for locale in [zh, en] {
                let exercises = inventory.sessions.flatMap { $0.session.exercises }
                XCTAssertEqual(exercises.count, 1)
                let exercise = try XCTUnwrap(exercises.first)
                XCTAssertEqual(exercise.sourceKind, .custom)
                XCTAssertEqual(
                    ExerciseDisplayNameResolver.resolve(
                        sourceKind: exercise.sourceKind,
                        sourceID: exercise.sourceID, snapshot: exercise.displayNameSnapshot.value, locale: locale),
                    "fictional-data 虚构动作甲")
                XCTAssertEqual(inventory.sessions.first?.session.trainingFocus, [.chest])
            }
        }
    }

    func testAndroidFCPAGoldensDecodeAndDisplayUnknownFictionalLabelsInBothLocales() throws {
        let zhBundle = try ExerciseLocalizationTests.languageBundle("zh-Hans")
        let enBundle = try ExerciseLocalizationTests.languageBundle("en")
        for vector in try vectors("fcpa") {
            let snapshot = try ArchiveFileCodec.decode(
                file: vector.bytes, password: ArchivePassword(importing: vector.password))
            XCTAssertEqual(try ArchiveFileCodec.encodePayload(snapshot).plaintext, vector.expected)
            let entries = try ArchiveViewerContent(snapshot: snapshot).exercises()
            XCTAssertEqual(entries.count, 1)
            let item = try XCTUnwrap(entries.first)
            XCTAssertEqual(ArchiveViewerPresentation.exerciseName(item, locale: zh), "fictional-data 虚构动作")
            XCTAssertEqual(ArchiveViewerPresentation.exerciseName(item, locale: en), "fictional-data 虚构动作")
            XCTAssertEqual(
                ArchiveViewerPresentation.exerciseMeta(item, bundle: zhBundle),
                "主：fictional-data 胸 · fictional-data 杠铃")
            XCTAssertEqual(
                ArchiveViewerPresentation.exerciseMeta(item, bundle: enBundle),
                "Primary: fictional-data 胸 · fictional-data 杠铃")
            XCTAssertNil(
                FCEquipmentIcon.icon(
                    equipmentClass: item.info?.equipment,
                    primaryMuscleGroup: item.info?.primaryMuscles.first))
        }
    }

    private func entry(
        primary: [String], secondary: [String] = [], equipment: String,
        name: String = "杠铃平板卧推", kind: ArchiveExerciseKind = .builtIn
    ) -> ArchiveExerciseEntry {
        ArchiveExerciseEntry(
            key: "e1", placeholderNumber: 1, kind: kind, isAssisted: false,
            info: ArchiveExerciseInfo(
                name: name, primaryMuscles: primary, secondaryMuscles: secondary, equipment: equipment))
    }

    private struct Vector {
        let bytes: Data
        let password: String
        let expected: Data
    }
    private func vectors(_ format: String) throws -> [Vector] {
        let root = ExerciseLocalizationTests.repo.appendingPathComponent("shared/contracts")
        func read(_ path: String) throws -> Data {
            let url = root.appendingPathComponent(path).standardizedFileURL.resolvingSymlinksInPath()
            XCTAssertTrue(url.path.hasPrefix(root.resolvingSymlinksInPath().path + "/"))
            return try Data(contentsOf: url)
        }
        let manifest = try XCTUnwrap(
            JSONSerialization.jsonObject(with: read("manifest-android.json")) as? [String: Any])
        let entries = try XCTUnwrap(manifest["vectors"] as? [[String: Any]])
            .filter { $0["iosAdapter"] as? String == "s4.\(format)" }
        XCTAssertEqual(entries.count, 2)
        let params = try XCTUnwrap(JSONSerialization.jsonObject(with: read("\(format)/params.json")) as? [String: Any])
        return try entries.map { entry in
            let bytes = try read(XCTUnwrap(entry["path"] as? String))
            XCTAssertEqual(
                SHA256.hash(data: bytes).map { String(format: "%02x", $0) }.joined(), entry["sha256"] as? String)
            let expected = try XCTUnwrap(
                JSONSerialization.jsonObject(with: read(XCTUnwrap(entry["expectedPath"] as? String))) as? [String: Any])
            let frames = try XCTUnwrap(expected["frames"] as? [[String: Any]])
            var target = Data()
            for frame in frames {
                let section = try XCTUnwrap(frame["section"] as? Int)
                let json = Data(try XCTUnwrap(frame["jsonUTF8"] as? String).utf8)
                if format == "fcpa" { target.append(UInt8(section >> 8)) }
                target.append(UInt8(section))
                let count = UInt32(json.count)
                for shift in stride(from: 24, through: 0, by: -8) {
                    target.append(UInt8(truncatingIfNeeded: count >> shift))
                }
                target.append(json)
            }
            return Vector(
                bytes: bytes, password: try XCTUnwrap(params[XCTUnwrap(entry["passwordKey"] as? String)] as? String),
                expected: target)
        }
    }
}

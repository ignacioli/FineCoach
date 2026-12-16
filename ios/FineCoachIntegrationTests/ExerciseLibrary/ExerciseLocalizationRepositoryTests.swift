import CoreData
import XCTest

@testable import FineCoach

// fictional-data: isolated temporary SQLite stores and invented custom names.
final class ExerciseLocalizationRepositoryTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_791_532_800)

    private func withRepository(_ body: (CoreDataExerciseRepository, PersistenceWriter) async throws -> Void)
        async throws
    {
        let store = try ArchiveExportFixtures.Store(inMemory: false)
        do {
            let repository = CoreDataExerciseRepository(writer: store.writer)
            try await repository.seedPlaceholderCatalogIfNeeded(now: now)
            try await body(repository, store.writer)
            try await store.controller.shutdownForTesting()
        } catch {
            try await store.controller.shutdownForTesting()
            throw error
        }
    }

    func testMultilingualSearchMatchesEnglishSourcePinyinInitialsAliasAndTaxonomies() async throws {
        try await withRepository { repository, _ in
            let all = try await repository.searchActive(query: "")
            let bench = try XCTUnwrap(all.first { $0.item.canonicalName.value == "杠铃平板卧推" })
            let incline = try XCTUnwrap(all.first { $0.item.canonicalName.value == "杠铃上斜卧推" })
            let band = try XCTUnwrap(all.first { $0.item.canonicalName.value == "弹力带站姿弯举" })
            let landmine = try XCTUnwrap(all.first { $0.item.canonicalName.value == "地雷管推举" })
            for query in [
                "Barbell Bench Press", "BARBELL BENCH", " \nbarbell bench\t", "杠铃平板卧推",
                "gang ling ping ban wo tui", "GLPBWT", "Chest", "胸", "Barbell", "杠铃", "Ba\u{0301}rbell Be\u{0302}nch",
            ] {
                let matches = try await repository.searchActive(query: query)
                XCTAssertTrue(matches.contains { $0.id == bench.id }, query)
            }
            for query in ["Barbell Incline Bench Press", "Incline Bench Press - Barbell"] {
                let matches = try await repository.searchActive(query: query)
                XCTAssertTrue(matches.contains { $0.id == incline.id }, query)
            }
            for (entry, queries) in [
                (band, ["tan li dai", "tld", "Resistance Band"]),
                (landmine, ["di lei", "dl"]),
            ] {
                for query in queries {
                    let matches = try await repository.searchActive(query: query)
                    XCTAssertTrue(matches.contains { $0.id == entry.id }, query)
                }
            }
            let plateLoaded = try await repository.searchActive(query: "Plate-Loaded")
            XCTAssertFalse(plateLoaded.isEmpty)
            _ = try await repository.setPreference(
                exerciseID: bench.id, alias: "Déjà 虚构别名", isFavorite: nil, isHidden: nil)
            for query in ["deja", "De\u{0301}ja\u{0300}", "别名", "bie ming", "bm"] {
                let matches = try await repository.searchActive(query: query)
                XCTAssertTrue(matches.contains { $0.id == bench.id }, query)
            }
            let custom = try await repository.createCustom(
                name: "Café 虚构动作", recordMode: .weightReps,
                id: StableExerciseID("fictional.cafe"), now: self.now)
            for query in ["cafe", "Cafe\u{0301}", "xu gou dong zuo", "xgdz"] {
                let matches = try await repository.searchActive(query: query)
                XCTAssertTrue(matches.contains { $0.id == custom.id }, query)
            }
            let fullWidth = try await repository.searchActive(query: "Ｂａｒｂｅｌｌ")
            XCTAssertFalse(fullWidth.contains { $0.id == bench.id })
            let internalSpaces = try await repository.searchActive(query: "Barbell  Bench")
            XCTAssertFalse(internalSpaces.contains { $0.id == bench.id })
            let after = try await repository.catalogItem(id: bench.id)
            XCTAssertEqual(after.canonicalName.value, "杠铃平板卧推")
            XCTAssertEqual(after.normalizedName, "杠铃平板卧推")
        }
    }

    func testChineseEnglishNamesConflictForCreateRenameAliasAndSessionOnlyWithoutEnglishClaims() async throws {
        try await withRepository { repository, writer in
            let initial = try await self.claims(writer)
            XCTAssertEqual(initial.count, 541)
            let bench = try await self.find(repository, query: "杠铃平板卧推")
            let incline = try await self.find(repository, query: "杠铃上斜卧推")
            let custom = try await repository.createCustom(
                name: "Fictional Unique Move", recordMode: .reps,
                id: StableExerciseID("fictional.rename"), now: self.now)
            for name in ["杠铃平板卧推", " \nbarbell bench press\t", "BARBELL INCLINE BENCH PRESS"] {
                try await self.assertConflict {
                    _ = try await repository.createCustom(
                        name: name, recordMode: .reps,
                        id: StableExerciseID(UUID().uuidString), now: self.now)
                }
                try await self.assertConflict {
                    _ = try await repository.updateCustom(id: custom.id, name: name, recordMode: .reps, now: self.now)
                }
                try await self.assertConflict {
                    _ = try await repository.setPreference(
                        exerciseID: custom.id, alias: name, isFavorite: nil, isHidden: nil)
                }
                try await self.assertConflict {
                    try await repository.acquireUnifiedClaim(
                        ExerciseNameClaim(
                            normalizedName: name, ownerKind: .sessionOnly,
                            ownerID: StableExerciseID("fictional.session"), scope: .currentSession))
                }
            }
            for alias in [incline.item.canonicalName.value, "Barbell Incline Bench Press"] {
                try await self.assertConflict {
                    _ = try await repository.setPreference(
                        exerciseID: bench.id, alias: alias, isFavorite: nil, isHidden: nil)
                }
            }
            for own in ["杠铃平板卧推", "Barbell Bench Press"] {
                let preference = try await repository.setPreference(
                    exerciseID: bench.id, alias: own, isFavorite: nil, isHidden: nil)
                XCTAssertEqual(preference.alias?.value, own)
            }
            let final = try await self.claims(writer)
            XCTAssertEqual(final.count, initial.count + 1)
            XCTAssertFalse(final.contains { $0.normalizedName == "Barbell Bench Press" })
            XCTAssertEqual(final.filter { $0.ownerKind == .builtIn }, initial)
            let unchanged = try await repository.catalogItem(id: custom.id)
            XCTAssertEqual(unchanged.canonicalName.value, "Fictional Unique Move")
        }
    }

    func testRetiredEnglishNameIsReusableAndWidthAndInternalWhitespaceAreNotFolded() async throws {
        try await withRepository { repository, writer in
            let retired = try XCTUnwrap(
                PlaceholderExerciseCatalogLoader.localizedMetadata().values.first { $0.retired })
            for name in [retired.englishName, "Ｂａｒｂｅｌｌ Ｂｅｎｃｈ Ｐｒｅｓｓ", "Barbell  Bench Press", "Fictional Café"] {
                let custom = try await repository.createCustom(
                    name: name, recordMode: .reps,
                    id: StableExerciseID(UUID().uuidString), now: self.now)
                XCTAssertEqual(custom.canonicalName.value, name.precomposedStringWithCanonicalMapping)
            }
            let claims = try await self.claims(writer)
            XCTAssertEqual(claims.count, 545)
            XCTAssertEqual(claims.filter { $0.ownerKind == .builtIn }.count, 541)
        }
    }

    func testPreferenceAliasesRemainVerbatimAndClearingRestoresLocalizedBuiltInName() async throws {
        try await withRepository { repository, _ in
            let bench = try await self.find(repository, query: "杠铃平板卧推")
            _ = try await repository.setPreference(
                exerciseID: bench.id, alias: "Fictional Coach Alias", isFavorite: true, isHidden: nil)
            let aliased = try await self.find(repository, query: "Fictional Coach Alias")
            XCTAssertEqual(aliased.displayedName, "Fictional Coach Alias")
            XCTAssertEqual(aliased.preference?.isFavorite, true)
            _ = try await repository.setPreference(exerciseID: bench.id, alias: " ", isFavorite: nil, isHidden: nil)
            let clearedMatches = try await repository.searchActive(query: "Barbell Bench")
            let cleared = try XCTUnwrap(clearedMatches.first { $0.id == bench.id })
            XCTAssertNil(cleared.preference?.alias)
            XCTAssertEqual(cleared.displayedName, "杠铃平板卧推")
            XCTAssertEqual(
                ExerciseDisplayNameResolver.resolve(
                    sourceKind: .builtIn, sourceID: cleared.id,
                    snapshot: cleared.item.canonicalName.value, locale: Locale(identifier: "en")), "Barbell Bench Press"
            )
        }
    }

    func testChineseReservationsFollowLiveCatalogAndEnglishReservationsFollowPackagedTranslations() async throws {
        let store = try ArchiveExportFixtures.Store(inMemory: false)
        do {
            let repository = CoreDataExerciseRepository(writer: store.writer)
            let owner = try StableExerciseID("fictional.before-catalog-sync")
            try await repository.acquireUnifiedClaim(
                ExerciseNameClaim(
                    normalizedName: "杠铃深蹲",
                    ownerKind: .sessionOnly, ownerID: owner, scope: .currentSession))
            try await assertConflict {
                try await repository.acquireUnifiedClaim(
                    ExerciseNameClaim(
                        normalizedName: "Barbell Squat",
                        ownerKind: .sessionOnly, ownerID: StableExerciseID("fictional.reserved-english"),
                        scope: .currentSession))
            }
            try await repository.seedPlaceholderCatalogIfNeeded(now: now)
            let hidden = try await repository.searchActive(query: "杠铃深蹲")
            XCTAssertFalse(hidden.contains { $0.item.canonicalName.value == "杠铃深蹲" })
            try await repository.releaseClaims(ownerID: owner)
            let visible = try await repository.searchActive(query: "杠铃深蹲")
            XCTAssertTrue(visible.contains { $0.item.canonicalName.value == "杠铃深蹲" })
            try await assertConflict {
                _ = try await repository.createCustom(
                    name: " 杠铃深蹲 ", recordMode: .reps,
                    id: StableExerciseID("fictional.reserved-chinese"), now: self.now)
            }
            let catalog = try PlaceholderExerciseCatalogLoader.loadFromBundle(Bundle(for: PersistenceController.self))
            let latin = try XCTUnwrap(
                catalog.exercises.first {
                    $0.retired != true && $0.canonicalName.range(of: "[A-Z]", options: .regularExpression) != nil
                })
            try await assertConflict {
                _ = try await repository.createCustom(
                    name: latin.canonicalName.lowercased(), recordMode: .reps,
                    id: StableExerciseID("fictional.chinese-latin-case"), now: self.now)
            }
            try await store.controller.shutdownForTesting()
        } catch {
            try await store.controller.shutdownForTesting()
            throw error
        }
    }

    private func assertConflict(_ body: () async throws -> Void, file: StaticString = #filePath, line: UInt = #line)
        async throws
    {
        do {
            try await body()
            XCTFail("Expected conflict", file: file, line: line)
        } catch { XCTAssertEqual(error as? DomainError, .conflict, file: file, line: line) }
    }

    private func find(_ repository: CoreDataExerciseRepository, query: String) async throws -> ExerciseLibraryEntry {
        let entries = try await repository.searchActive(query: query)
        return try XCTUnwrap(entries.first)
    }

    private func claims(_ writer: PersistenceWriter) async throws -> [ExerciseNameClaim] {
        try await writer.read { context in
            try ExerciseManagedObjectMapping.fetchClaims(scope: .activeCatalog, in: context)
                .map { try ExerciseManagedObjectMapping.makeClaim(from: $0) }.sorted {
                    $0.normalizedName < $1.normalizedName
                }
        }
    }
}

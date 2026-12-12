import CryptoKit
import Foundation
import XCTest

final class LocalizationCompletenessTests: XCTestCase {
    func testAllCatalogBranchesAreTranslatedAndHaveMatchingArguments() throws {
        for name in ["Localizable", "AppShortcuts", "InfoPlist"] {
            for (key, entry) in try LocalizationTestSupport.catalog(name) {
                let languages = try XCTUnwrap(entry["localizations"] as? [String: [String: Any]], "\(name):\(key)")
                for language in ["en", "zh-Hans"] {
                    let node = try XCTUnwrap(languages[language], "\(name):\(key):\(language)")
                    let units = LocalizationTestSupport.units(in: node)
                    XCTAssertFalse(units.isEmpty, "\(name):\(key):\(language)")
                    for unit in units {
                        XCTAssertEqual(unit["state"] as? String, "translated", "\(name):\(key):\(language)")
                        let value = try XCTUnwrap(unit["value"] as? String)
                        XCTAssertFalse(value.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, "\(name):\(key)")
                    }
                    try assertPluralBranches(node, language: language, context: "\(name):\(key)")
                }
                let chinese = try LocalizationTestSupport.expandedValues(XCTUnwrap(languages["zh-Hans"]))
                let english = try LocalizationTestSupport.expandedValues(XCTUnwrap(languages["en"]))
                let expected = LocalizationTestSupport.signature(try XCTUnwrap(chinese.first))
                for value in chinese + english {
                    XCTAssertEqual(LocalizationTestSupport.signature(value), expected, "\(name):\(key): \(value)")
                }
            }
        }
    }

    func testPlaceholderInspectionPreservesTypesPositionsAndMultiplicity() throws {
        XCTAssertEqual(LocalizationTestSupport.signature("%2$lld / %1$@"), ["1:@", "2:lld"])
        XCTAssertEqual(LocalizationTestSupport.signature("%@ %lld"), ["1:@", "2:lld"])
        XCTAssertNotEqual(LocalizationTestSupport.signature("%d"), LocalizationTestSupport.signature("%lld"))
        XCTAssertNotEqual(LocalizationTestSupport.signature("%1$@ %1$@"), LocalizationTestSupport.signature("%@ %@"))
        XCTAssertEqual(LocalizationTestSupport.signature("18% · 100%%"), [])
        let node: [String: Any] = [
            "stringUnit": ["value": "%#@count@"],
            "substitutions": [
                "count": [
                    "argNum": 1, "formatSpecifier": "lld",
                    "variations": [
                        "plural": [
                            "one": ["stringUnit": ["value": "%lld rep"]],
                            "other": ["stringUnit": ["value": "%lld reps"]],
                        ]
                    ],
                ]
            ],
        ]
        XCTAssertEqual(try LocalizationTestSupport.expandedValues(node).sorted(), ["%lld rep", "%lld reps"])
        XCTAssertThrowsError(try LocalizationTestSupport.expandedValues(["stringUnit": ["value": "%#@missing@"]]))
    }

    func testSourceCJKIsLimitedToTheReviewedContentOfExplicitExemptions() throws {
        var seen: Set<String> = []
        for directory in ["FineCoachApp", "FineCoachWidgets"] {
            let root = LocalizationTestSupport.iosRoot.appendingPathComponent(directory)
            let enumerator = try XCTUnwrap(FileManager.default.enumerator(at: root, includingPropertiesForKeys: nil))
            for case let url as URL in enumerator where url.pathExtension == "swift" {
                let file = url.path.replacingOccurrences(of: LocalizationTestSupport.iosRoot.path + "/", with: "")
                let lines = LocalizationTestSupport.cjkLines(try String(contentsOf: url, encoding: .utf8))
                guard !lines.isEmpty else { continue }
                guard let exemption = Self.exemptions[file] else {
                    XCTFail("Unreviewed CJK source in \(file): \(lines)")
                    continue
                }
                seen.insert(file)
                XCTAssertFalse(exemption.reason.isEmpty)
                XCTAssertEqual(lines.count, exemption.count, "New or removed CJK line in \(file)")
                XCTAssertEqual(digest(lines), exemption.digest, "CJK content changed in \(file): \(exemption.reason)")
            }
        }
        XCTAssertEqual(seen, Set(Self.exemptions.keys), "Remove stale exemptions explicitly")
    }

    func testCommentLexerPreservesLiteralsAndRejectsAdditionalCJKEvenInExemptFiles() {
        let source = ##"""
            // 中文注释
            let url = "https://example.invalid" // 中文注释
            /* nested /* 中文 */ comment */ let value = "保留"
            let raw = #"// 字符串"#
            """##
        XCTAssertEqual(LocalizationTestSupport.cjkLines("let punctuation = \" · 、\""), [])
        XCTAssertEqual(LocalizationTestSupport.cjkLines("let extensionHan = \"𠀀\"").count, 1)
        let lines = LocalizationTestSupport.cjkLines(source)
        XCTAssertEqual(lines, ["let value = \"保留\"", "let raw = #\"// 字符串\"#"])
        XCTAssertNotEqual(digest(lines), digest(LocalizationTestSupport.cjkLines(source + "\nlet extra = \"新增\"")))
    }

    private func assertPluralBranches(_ node: [String: Any], language: String, context: String) throws {
        if let variations = node["variations"] as? [String: Any] {
            let plural = try XCTUnwrap(variations["plural"] as? [String: Any], context)
            XCTAssertNotNil(plural["other"], context)
            if language == "en" { XCTAssertNotNil(plural["one"], context) }
        }
        for value in node.values {
            if let child = value as? [String: Any] {
                try assertPluralBranches(child, language: language, context: context)
            }
        }
    }

    private func digest(_ lines: [String]) -> String {
        SHA256.hash(data: Data(lines.joined(separator: "\n").utf8)).map { String(format: "%02x", $0) }.joined()
    }

    private struct Exemption {
        let reason: String
        let count: Int
        let digest: String
    }

    private static let exemptions: [String: Exemption] = [
        "FineCoachApp/App/AppEnvironment.swift": Exemption(
            reason: "虚构用户 / 动作 / 备注 fixture", count: 2,
            digest: "d8a7c95e000f99fe7876c54a35406cab6b24d44ecbb203437ba5be504aaf2517"),
        "FineCoachApp/Core/Application/ExerciseProvenanceValidator.swift": Exemption(
            reason: "D02 分类 / 目录 / 映射", count: 2,
            digest: "714e5ad299d94aab46667973ed6bc635cbf7f43badcd27b129268167ea740038"),
        "FineCoachApp/Core/Domain/Archive/ArchiveExportPolicy.swift": Exemption(
            reason: "冻结 canonical / wire 标签", count: 1,
            digest: "c65ad20cdab2dc9b62bdc0f86e564c2e896e70585c8e255f8b02b2a5aa745718"),
        "FineCoachApp/Core/Domain/BodyMetric.swift": Exemption(
            reason: "冻结 canonical / wire 标签", count: 8,
            digest: "e5db38aa5554b297d917dff68e4f3723d9dc2d25e9117c9c777435b8e367a912"),
        "FineCoachApp/Core/Domain/BodyPart.swift": Exemption(
            reason: "D02 分类 / 目录 / 映射", count: 8,
            digest: "1c821894f374445f3744ad9310fc3ea45514a52ddd22641d42049f49d0a1d741"),
        "FineCoachApp/Core/Domain/DurationTextParser.swift": Exemption(
            reason: "双语输入匹配 regex", count: 6, digest: "3ca7daaadf22c78078419218772ae4989d03665a0e1533aa86fdfcd9adaec601"
        ),
        "FineCoachApp/Core/Domain/Exercise.swift": Exemption(
            reason: "D02 分类 / 目录 / 映射", count: 2,
            digest: "24704eb0c7cfdf8ee67b15f423c618473f1b4d1b43266aafd64255ba99c4ea8a"),
        "FineCoachApp/Core/Platform/ArchiveExportDebugSeed.swift": Exemption(
            reason: "D02 seed / harness", count: 45,
            digest: "0062acc88dd26712a55e69f7845035fb8bd5fa0c76a89fe141b3d9038b3334ac"),
        "FineCoachApp/Core/Platform/ArchiveViewerDebugSeed.swift": Exemption(
            reason: "D02 seed / harness", count: 11,
            digest: "46e53c6cc7156c3ee66b1718d4e60f3dc2918065d32a4eda32182095b096a391"),
        "FineCoachApp/Core/Platform/T116PerformanceHarness.swift": Exemption(
            reason: "D02 seed / harness", count: 2,
            digest: "b195047353f77145de5ba8a19785c712fc600c7ce60b93ef4f6171cf96bf9c37"),
        "FineCoachApp/DesignSystem/Components/FCEquipmentIcon.swift": Exemption(
            reason: "D02 分类 / 目录 / 映射", count: 18,
            digest: "8a26fa07e0f8ed449e1c44db4bf3504432c8da69c3d050110f0a267ede13c6a6"),
        "FineCoachApp/DesignSystem/Components/FCListRow.swift": Exemption(
            reason: "虚构用户 / 动作 / 备注 fixture", count: 8,
            digest: "fb272be93cb0df850748358a4f07af6cfc6842c8b3f846ff16397f6514c4b9a9"),
        "FineCoachApp/DesignSystem/Components/FCPageHeader.swift": Exemption(
            reason: "虚构用户 / 动作 / 备注 fixture", count: 3,
            digest: "069b151366b112bc88cb0771bbb553a2b8df4ba65c830ba86499bde919c5c329"),
        "FineCoachApp/DesignSystem/Components/FCSetRow.swift": Exemption(
            reason: "公开 enum rawValue 兼容值", count: 3,
            digest: "324a127b3e357c7de4b64c05409e67617a74129376f22248fec309c1af44052d"),
        "FineCoachApp/Features/History/SessionGainsSectionView.swift": Exemption(
            reason: "开发期 Preview 名称; 虚构用户 / 动作 / 备注 fixture", count: 4,
            digest: "c6e33e3425d9f871c392d0a6cf12d6d9bbddb52781d2c2fb90e449c5eb5fdec1"),
        "FineCoachApp/Features/Insights/InsightRowView.swift": Exemption(
            reason: "开发期 Preview 名称; 虚构用户 / 动作 / 备注 fixture", count: 5,
            digest: "daaba7991826c572dd38bba5d0a28fdf0d447b1133938088b66a9df79f4b30ea"),
    ]
}

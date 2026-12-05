// fictional-data: deterministic S5 exercise copy and timing vectors only.
import CryptoKit
import Foundation
import XCTest

@testable import FineCoach

final class S5SharedVectorTests: XCTestCase {
    func testActivity() throws {
        let manifestURL = VectorFiles.root.appendingPathComponent("s5-manifest.json")
        let manifest = try VectorFiles.decoded(manifestURL)
        let entries = try XCTUnwrap(manifest["vectors"] as? [[String: Any]])
        XCTAssertEqual(manifest["version"] as? Int, 1)
        XCTAssertEqual(manifest["count"] as? Int, 8)
        XCTAssertEqual(entries.count, 8)
        XCTAssertEqual(Set(entries.compactMap { $0["id"] as? String }).count, 8)
        for entry in entries {
            let file = VectorFiles.root.appendingPathComponent(try XCTUnwrap(entry["path"] as? String))
            XCTAssertTrue(file.standardizedFileURL.path.hasPrefix(VectorFiles.root.appendingPathComponent("s5").standardizedFileURL.path + "/"))
            XCTAssertEqual(try digest(file), entry["sha256"] as? String)
            let root = try VectorFiles.decoded(file)
            XCTAssertEqual(root["id"] as? String, entry["id"] as? String)
            XCTAssertEqual(entry["androidAdapter"] as? String, "s5.activity")
            XCTAssertEqual(entry["iosAdapter"] as? String, "s5.activity")
            let given = try XCTUnwrap(root["given"] as? [String: Any])
            let clock = try XCTUnwrap(given["clock"] as? [String: String])
            let now = try instant(XCTUnwrap(clock["now"]))
            try SharedVectorRunner(conformance: false).run(
                Data(contentsOf: file), filename: file.lastPathComponent, extraOps: ["s5.activity"]
            ) { op, args in
                XCTAssertEqual(op, "s5.activity")
                let exercise = try XCTUnwrap(args["exerciseName"] as? String)
                let count = try XCTUnwrap(args["completedSetCount"] as? Int)
                let end = try (args["restEndsAt"] as? String).map(self.instant)
                let content = SessionActivityAttributes.ContentState(
                    exerciseName: exercise, completedSetCount: count, restEndsAt: end)
                let overdue = SessionActivityContent.isOverdue(content, now: now)
                // AD-06 adapts the iOS compact timer to Android's system chronometer.
                let chip: String? = overdue ? SessionActivityContent.overdueLabel
                    : (end != nil || count == 0 ? nil : SessionActivityContent.compactTrailingText(content, now: now))
                return [
                    "title": SessionActivityContent.title(content),
                    "secondary": SessionActivityContent.secondaryText(content, now: now) as Any? ?? NSNull(),
                    "overdue": overdue,
                    "compact": SessionActivityContent.compactTrailingText(content, now: now),
                    "chip": chip as Any? ?? NSNull(),
                    "restBody": RestEndNotification.body(exerciseName: exercise),
                ] as [String: Any]
            }
            try VectorFiles.report(file)
        }
        print("S5-MANIFEST sha256=\(try digest(manifestURL)) count=8 executed=8")
    }
    private func instant(_ text: String) throws -> Date {
        let formatter = ISO8601DateFormatter()
        if text.contains(".") { formatter.formatOptions.insert(.withFractionalSeconds) }
        return try XCTUnwrap(formatter.date(from: text))
    }
    private func digest(_ url: URL) throws -> String {
        SHA256.hash(data: try Data(contentsOf: url)).map { String(format: "%02x", $0) }.joined()
    }
}

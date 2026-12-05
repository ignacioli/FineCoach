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
        XCTAssertEqual(manifest["count"] as? Int, 17)
        XCTAssertEqual(entries.count, 17)
        XCTAssertEqual(Set(entries.compactMap { $0["id"] as? String }).count, 17)
        for entry in entries {
            let file = VectorFiles.root.appendingPathComponent(try XCTUnwrap(entry["path"] as? String))
            XCTAssertTrue(file.standardizedFileURL.path.hasPrefix(VectorFiles.root.appendingPathComponent("s5").standardizedFileURL.path + "/"))
            XCTAssertEqual(try digest(file), entry["sha256"] as? String)
            let root = try VectorFiles.decoded(file)
            XCTAssertEqual(root["id"] as? String, entry["id"] as? String)
            XCTAssertEqual(entry["androidAdapter"] as? String, entry["iosAdapter"] as? String)
            XCTAssertTrue(["s5.activity", "s5.widget"].contains(entry["iosAdapter"] as? String ?? ""))
            let given = try XCTUnwrap(root["given"] as? [String: Any])
            let clock = try XCTUnwrap(given["clock"] as? [String: String])
            let now = try instant(XCTUnwrap(clock["now"]))
            try SharedVectorRunner(conformance: false).run(
                Data(contentsOf: file), filename: file.lastPathComponent, extraOps: ["s5.activity", "s5.widget"]
            ) { op, args in
                if op == "s5.widget" {
                    var calendar = Calendar(identifier: .gregorian)
                    calendar.timeZone = try XCTUnwrap(TimeZone(identifier: XCTUnwrap(given["timeZone"] as? String)))
                    let rows = try XCTUnwrap(args["appointments"] as? [[String: String]])
                    var names: [StableUUID: String] = [:]
                    let appointments = try rows.map { row -> Appointment in
                        let id = StableUUID(try XCTUnwrap(UUID(uuidString: XCTUnwrap(row["id"]))))
                        names[id] = row["name"]
                        let date = try XCTUnwrap(row["date"]).split(separator: "-").compactMap { Int($0) }
                        let time = try XCTUnwrap(row["time"]).split(separator: ":").compactMap { Int($0) }
                        return try Appointment(id: id, studentID: id, seriesID: nil,
                            date: LocalDate(year: date[0], month: date[1], day: date[2]),
                            startTime: LocalTime(hour: time[0], minute: time[1]),
                            status: XCTUnwrap(AppointmentStatus(rawValue: XCTUnwrap(row["status"]))),
                            createdAtUTC: now, updatedAtUTC: now)
                    }
                    let p = WidgetTodaySnapshot.build(appointments: appointments, studentDisplayName: { names[$0] ?? "" }, now: now, calendar: calendar)
                    let formatter = ISO8601DateFormatter()
                    return ["state": String(describing: p.displayState(at: now, calendar: calendar)),
                        "remaining": p.remainingCount(at: now, calendar: calendar),
                        "next": p.nextEntry(at: now, calendar: calendar)?.appointmentID.lowercased() as Any? ?? NSNull(),
                        "medium": p.mediumEntries(at: now, calendar: calendar).map { $0.appointmentID.lowercased() },
                        "finished": p.finishedCount,
                        "timeline": WidgetTodaySnapshot.timelineDates(snapshot: p, now: now, calendar: calendar).map { formatter.string(from: $0) }]
                }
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
        print("S5-MANIFEST sha256=\(try digest(manifestURL)) count=17 executed=17")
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

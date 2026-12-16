import Foundation
import XCTest

@testable import FineCoach

final class EnglishSystemEntryTests: XCTestCase {
    private func englishBundle() throws -> Bundle {
        try XCTUnwrap(Bundle(path: XCTUnwrap(Bundle.main.path(forResource: "en", ofType: "lproj"))))
    }

    func testWidgetTodayProjectionUsesEnglishWithoutStudentNamesInGenericCopy() throws {
        let bundle = try englishBundle()
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = try XCTUnwrap(TimeZone(secondsFromGMT: 0))
        let now = try XCTUnwrap(ISO8601DateFormatter().date(from: "2026-09-25T09:00:00Z"))
        let entries = [1, 2].map {
            WidgetTodaySnapshot.Entry(
                startAtUTC: now.addingTimeInterval(Double($0) * 3600), studentDisplayName: "PRIVATE_STUDENT",
                appointmentID: "fictional-\($0)")
        }
        let snapshot = WidgetTodaySnapshot(
            localDate: WidgetTodaySnapshot.dateKey(now, calendar: calendar), generatedAtUTC: now,
            entries: entries, finishedCount: 0)
        XCTAssertEqual(snapshot.remainingText(at: now, calendar: calendar, bundle: bundle), "2 left today")
        XCTAssertEqual(snapshot.nextText(at: now, calendar: calendar, bundle: bundle), "Next: 10:00")
        for (finished, expected) in [(0, "No sessions today"), (1, "All done for today")] {
            let empty = WidgetTodaySnapshot(
                localDate: snapshot.localDate, generatedAtUTC: now, entries: [], finishedCount: finished)
            let text = WidgetTodaySnapshot.emptyText(
                for: empty.displayState(at: now, calendar: calendar), bundle: bundle)
            XCTAssertEqual(text, expected)
            XCTAssertFalse(text.contains("PRIVATE_STUDENT"))
        }
        XCTAssertFalse(snapshot.nextText(at: now, calendar: calendar, bundle: bundle).contains("PRIVATE_STUDENT"))
    }

    func testLiveActivityUsesExplicitEnglishBundleForAllStates() throws {
        let bundle = try englishBundle()
        let now = Date(timeIntervalSince1970: 1_700_000_000)
        typealias Content = SessionActivityAttributes.ContentState
        let empty = Content(exerciseName: "", completedSetCount: 0, restEndsAt: nil)
        XCTAssertEqual(SessionActivityContent.title(empty, bundle: bundle), "In Progress")
        XCTAssertNil(SessionActivityContent.secondaryText(empty, now: now, bundle: bundle))
        for (count, expected) in [(1, "1 set completed"), (2, "2 sets completed")] {
            let content = Content(exerciseName: "Synthetic Squat", completedSetCount: count, restEndsAt: nil)
            XCTAssertEqual(SessionActivityContent.title(content, bundle: bundle), "Synthetic Squat")
            XCTAssertEqual(SessionActivityContent.secondaryText(content, now: now, bundle: bundle), expected)
            XCTAssertEqual(
                SessionActivityContent.compactTrailingText(content, now: now, bundle: bundle),
                count == 1 ? "1 set" : "2 sets")
        }
        let resting = Content(
            exerciseName: "Synthetic Squat", completedSetCount: 1, restEndsAt: now.addingTimeInterval(30))
        XCTAssertEqual(SessionActivityContent.secondaryText(resting, now: now, bundle: bundle), "Set 1 · Rest")
        XCTAssertEqual(SessionActivityContent.compactTrailingText(resting, now: now, bundle: bundle), "0:30")
        XCTAssertEqual(
            SessionActivityContent.secondaryText(resting, now: now.addingTimeInterval(30), bundle: bundle),
            "Set 1 · Rest Ended")
        XCTAssertEqual(SessionActivityContent.overdueText(bundle: bundle), "Overdue")
    }

    func testAppShortcutPhrasesResolveFromExplicitEnglishTable() throws {
        let bundle = try englishBundle()
        for action in ["Today", "Start Session", "Resume Session"] {
            let phrase = "${applicationName} " + action
            XCTAssertEqual(bundle.localizedString(forKey: phrase, value: "__MISSING__", table: "AppShortcuts"), phrase)
        }
        XCTAssertEqual(
            bundle.localizedString(forKey: "shortcut.startTraining.title", value: "__MISSING__", table: nil),
            "Start Session")
    }

    func testExportFileNameUsesExplicitBundleAndContainsOnlyPrefixAndTime() throws {
        let now = try XCTUnwrap(ISO8601DateFormatter().date(from: "2026-09-25T18:30:00Z"))
        let zone = try XCTUnwrap(TimeZone(secondsFromGMT: 0))
        let file = ArchiveExportPolicy.fileName(snapshotAtUTC: now, timeZone: zone, bundle: try englishBundle())
        XCTAssertEqual(file, "FineCoach-Archive-20260925-1830.fcarchive")
        XCTAssertNotNil(file.range(of: #"^FineCoach-Archive-\d{8}-\d{4}\.fcarchive$"#, options: .regularExpression))
        let chinese = try XCTUnwrap(Bundle(path: XCTUnwrap(Bundle.main.path(forResource: "zh-Hans", ofType: "lproj"))))
        XCTAssertEqual(
            ArchiveExportPolicy.fileName(snapshotAtUTC: now, timeZone: zone, bundle: chinese),
            "FineCoach-档案-20260925-1830.fcarchive")
    }
}

import Foundation
import XCTest

@testable import FineCoach

final class InternationalFormattingTests: XCTestCase {
    private let english = Locale(identifier: "en_US")
    private let chinese = Locale(identifier: "zh_Hans_CN")

    func testSetDurationBilingualParsingAndMixedLanguageRejection() {
        for text in ["5 分 30 秒", "5m 30s", "5m30s"] {
            XCTAssertEqual(DurationTextParser.parseSeconds(text), "330", text)
        }
        for text in ["5 分", "5m"] { XCTAssertEqual(DurationTextParser.parseSeconds(text), "300", text) }
        for text in ["30 秒", "30s", "30"] { XCTAssertEqual(DurationTextParser.parseSeconds(text), "30", text) }
        XCTAssertEqual(DurationTextParser.parseSeconds("30.25"), "30.25")
        for text in ["5分30s", "5m30秒", "1.5m", "5m30s!"] {
            XCTAssertNil(DurationTextParser.parseSeconds(text), text)
        }
    }

    func testSessionDurationBilingualParsingAndMixedLanguageRejection() {
        for text in ["1 小时 12 分", "1h 12m", "1h12m"] {
            XCTAssertEqual(DurationTextParser.parseSessionDurationSeconds(text), "4320", text)
        }
        for text in ["2 小时", "2h"] {
            XCTAssertEqual(DurationTextParser.parseSessionDurationSeconds(text), "7200", text)
        }
        for text in ["55 分", "55 分钟", "55m", "55"] {
            XCTAssertEqual(DurationTextParser.parseSessionDurationSeconds(text), "3300", text)
        }
        for text in ["1小时12m", "1h12分", "1.5h", "55.5", "30s"] {
            XCTAssertNil(DurationTextParser.parseSessionDurationSeconds(text), text)
        }
    }

    func testSetDurationEditingUsesExplicitLocaleAndRoundTrips() {
        for (seconds, en, zh) in [
            ("330", "5m 30s", "5 分 30 秒"), ("300", "5m", "5 分"), ("30", "30s", "30 秒"), ("0", "0s", "0 秒"),
        ] {
            XCTAssertEqual(DurationTextParser.formatForEditing(secondsText: seconds, locale: english), en)
            XCTAssertEqual(DurationTextParser.formatForEditing(secondsText: seconds, locale: chinese), zh)
            XCTAssertEqual(DurationTextParser.parseSeconds(en), seconds)
            XCTAssertEqual(DurationTextParser.parseSeconds(zh), seconds)
        }
        XCTAssertEqual(DurationTextParser.formatForEditing(secondsText: "30.75", locale: english), "30s")
        XCTAssertEqual(DurationTextParser.formatForEditing(secondsText: "invalid", locale: english), "")
    }

    func testSessionDurationEditingUsesExplicitLocaleAndExistingRounding() {
        for (seconds, en, zh) in [
            ("43500", "12h 5m", "12 小时 5 分"), ("7200", "2h", "2 小时"), ("3300", "55m", "55 分"), ("30", "1m", "1 分"),
            ("29", "0m", "0 分"),
        ] {
            XCTAssertEqual(DurationTextParser.formatSessionDurationForEditing(seconds: seconds, locale: english), en)
            XCTAssertEqual(DurationTextParser.formatSessionDurationForEditing(seconds: seconds, locale: chinese), zh)
        }
    }

    func testSetDurationOverflowIsRejected() {
        for text in ["\(Int.max)m", "\(Int.max)分", "\(Int.max)m1s", "1m\(Int.max)s"] {
            XCTAssertNil(DurationTextParser.parseSeconds(text), text)
        }
    }

    func testWeightRepsAndSideFormats() throws {
        var values = Values()
        values.weightValue = try DecimalValue("120")
        values.repetitionCount = try DecimalValue("8")
        XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: english), "120 kg × 8")
        values.side = .left
        XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: english), "L 120 kg × 8")
        XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: chinese), "左 120 kg × 8")
        values.side = .right
        XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: english), "R 120 kg × 8")
        values.side = .bilateral
        values.weightValue = try DecimalValue("10")
        XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: english), "10 kg (bilateral) × 8")
        XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: chinese), "10 kg（双侧） × 8")
        values.leftValue = try DecimalValue("8")
        values.rightValue = try DecimalValue("8")
        values.repetitionCount = try DecimalValue("10")
        XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: english), "8 kg each × 10")
        XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: chinese), "每侧 8 kg × 10")
        values.rightValue = try DecimalValue("9")
        XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: english), "L 8 kg / R 9 kg × 10")
        XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: chinese), "左 8 kg / 右 9 kg × 10")
        XCTAssertEqual(
            TrainingSetDisplayFormatting.summary(for: values, weightUnit: "lb", locale: english), "L 8 lb / R 9 lb × 10"
        )
    }

    func testRepPluralAndCanonicalPrecision() throws {
        var values = Values()
        values.recordMode = .reps
        for (number, en) in [
            ("1", "1 rep"), ("20", "20 reps"), ("0", "0 reps"), ("9223372036854775808", "9223372036854775808 reps"),
        ] {
            values.repetitionCount = try DecimalValue(number)
            XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: english), en)
            XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: chinese), "\(number) 次")
        }
    }

    func testDurationAndCardioSummaries() throws {
        var values = Values()
        values.recordMode = .duration
        values.durationSeconds = try DecimalValue("330")
        XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: english), "5m 30s")
        values.recordMode = .cardio
        values.durationSeconds = try DecimalValue("1200")
        values.distanceValue = try DecimalValue("3.2")
        values.resistanceValue = try DecimalValue("5")
        XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: english), "20m · 3.2 km · Level 5")
        XCTAssertEqual(TrainingSetDisplayFormatting.summary(for: values, locale: chinese), "20 分 · 3.2 km · 阻力 5")
        values.speedValue = try DecimalValue("8.5")
        XCTAssertEqual(
            TrainingSetDisplayFormatting.summary(for: values, locale: english), "20m · 3.2 km · Speed 8.5 · Level 5")
    }

    func testDateTemplatesUseExplicitEnglishAndChineseLocales() throws {
        let date = try LocalDate(year: 2026, month: 9, day: 25)
        for (style, en, zh) in [
            (DateTextFormatting.Style.monthDay, "Sep 25", "9月25日"), (.fullDate, "Sep 25, 2026", "2026年9月25日"),
            (.monthYear, "September 2026", "2026年9月"), (.weekday, "Fri", "周五"),
        ] {
            XCTAssertEqual(DateTextFormatting.string(from: date, style: style, locale: english), en)
            XCTAssertEqual(DateTextFormatting.string(from: date, style: style, locale: chinese), zh)
        }
        XCTAssertEqual(DateTextFormatting.dayWithWeekday(date, locale: english), "Sep 25 · Fri")
        XCTAssertEqual(DateTextFormatting.dayWithWeekday(date, locale: chinese), "9月25日 · 周五")
    }

    func testDatePresentationsRetainTheirExistingChineseSeparators() throws {
        let date = try LocalDate(year: 2026, month: 9, day: 25)
        XCTAssertEqual(TodayDatePresentation.longDay(date, locale: chinese), "9月25日 · 周五")
        XCTAssertEqual(CalendarDatePresentation.yearMonth(date, locale: english), "September 2026")
        XCTAssertEqual(AppointmentEditorFormatting.monthDay(date, locale: english), "Sep 25")
        XCTAssertEqual(ArchiveViewerPresentation.day(date, locale: chinese), "9月25日 周五")
        XCTAssertEqual(ArchiveViewerPresentation.day(date, locale: english), "Sep 25 · Fri")
        let calendar = Calendar(identifier: .gregorian)
        XCTAssertEqual(HistoryPresentation.day(date.startOfDay(calendar: calendar), locale: english), "Sep 25 · Fri")
        XCTAssertEqual(HistoryPresentation.day(date.startOfDay(calendar: calendar), locale: chinese), "9月25日 周五")
        XCTAssertEqual(ArchiveExportPresentation.fullDate(date, locale: chinese), "2026年9月25日")
        let file = URL(fileURLWithPath: "/tmp/FineCoach-Archive-20260925-1830.fcarchive")
        XCTAssertEqual(ArchiveImportPresentation.fileDisplayName(file, locale: english), "Training Archive · Sep 25")
        XCTAssertEqual(ArchiveImportPresentation.fileDisplayName(file, locale: chinese), "个人训练档案 · 9月25日")
    }

    func testEnglishPackageBalanceAndAppointmentPreviewSelectOneAndOther() throws {
        let bundle = try XCTUnwrap(Bundle(path: XCTUnwrap(Bundle.main.path(forResource: "en", ofType: "lproj"))))
        func format(_ key: String, _ arguments: CVarArg...) -> String {
            String(
                format: bundle.localizedString(forKey: key, value: "__MISSING__", table: nil), locale: english,
                arguments: arguments)
        }
        XCTAssertEqual(format("coursePackages.balanceFormat", 1, 8), "1 / 8 credit left")
        XCTAssertEqual(format("coursePackages.balanceFormat", 2, 8), "2 / 8 credits left")
        XCTAssertEqual(
            format("appointmentEditor.previewFormat", 1, "Sep 1", "Sep 8", 1),
            "Will create 1 session (Sep 1 – Sep 8, every 1 day)")
        XCTAssertEqual(
            format("appointmentEditor.previewFormat", 2, "Sep 1", "Sep 8", 2),
            "Will create 2 sessions (Sep 1 – Sep 8, every 2 days)")
        XCTAssertEqual(format("appointmentEditor.seriesCountFormat", 1), "1 time total")
        XCTAssertEqual(format("appointmentEditor.seriesCountFormat", 2), "2 times total")
        XCTAssertEqual(format("creditTrail.balanceFormat", 1), "Current balance: 1 credit")
        XCTAssertEqual(format("creditTrail.balanceFormat", 2), "Current balance: 2 credits")
        XCTAssertEqual(format("share.gains.records.format", 1), "1 new PR")
        XCTAssertEqual(format("share.gains.records.format", 2), "2 new PRs")
        XCTAssertEqual(format("archive.export.preview.summariesSection", Int64(1)), "Session Summaries · 1 summary")
        XCTAssertEqual(format("archive.export.preview.summariesSection", Int64(2)), "Session Summaries · 2 summaries")
        XCTAssertEqual(format("archive.export.preview.builtInValue", Int64(1)), "1 exercise (name, muscles, equipment)")
        XCTAssertEqual(
            format("archive.export.preview.builtInValue", Int64(2)), "2 exercises (name, muscles, equipment)")
        XCTAssertEqual(TrainingSetDisplayFormatting.repetitions("1", locale: english), "1 rep")
        XCTAssertEqual(TrainingSetDisplayFormatting.repetitions("20", locale: english), "20 reps")
    }

    private struct Values: TrainingSetDisplayValues {
        var recordMode: RecordMode = .weightReps
        var weightValue: DecimalValue?
        var repetitionCount: DecimalValue?
        var durationSeconds: DecimalValue?
        var side: SetSide = .none
        var leftValue: DecimalValue?
        var rightValue: DecimalValue?
        var distanceValue: DecimalValue?
        var speedValue: DecimalValue?
        var resistanceValue: DecimalValue?
    }
}

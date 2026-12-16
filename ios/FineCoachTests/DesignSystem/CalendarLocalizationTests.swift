import Foundation
import XCTest

@testable import FineCoach

final class CalendarLocalizationTests: XCTestCase {
    func testCalendarHeaderUsesTheApprovedChineseGlyphsAndEnglishShortNames() {
        XCTAssertEqual(
            CalendarDatePresentation.weekdaySymbols(locale: Locale(identifier: "zh_Hans_CN")),
            ["日", "一", "二", "三", "四", "五", "六"])
        XCTAssertEqual(
            CalendarDatePresentation.weekdaySymbols(locale: Locale(identifier: "en_US")),
            ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"])
    }
}

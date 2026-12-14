import XCTest

@testable import FineCoach

@MainActor
final class TrendsViewPointLabelTests: XCTestCase {
    func testWholeNumberDropsTrailingDecimal() {
        XCTAssertEqual(TrendsView.pointLabel(40, unit: "kg"), "40 kg")
    }

    func testFractionalValueKeepsOneDecimalPlace() {
        XCTAssertEqual(TrendsView.pointLabel(40.5, unit: "kg"), "40.5 kg")
    }

    func testRoundsToOneDecimalPlace() {
        XCTAssertEqual(TrendsView.pointLabel(40.27, unit: "kg"), "40.3 kg")
        XCTAssertEqual(TrendsView.pointLabel(40.24, unit: "kg"), "40.2 kg")
    }

    func testRoundingUpToWholeNumberDropsTrailingDecimal() {
        // 40.96 rounds to 41.0, which must render as "41", not "41.0".
        XCTAssertEqual(TrendsView.pointLabel(40.96, unit: "kg"), "41 kg")
    }

    func testZeroDropsTrailingDecimal() {
        XCTAssertEqual(TrendsView.pointLabel(0, unit: "次"), "0 次")
    }

    func testConvertedUnitsRetainTwoPlacesAndPercentHasNoSpace() {
        XCTAssertEqual(TrendLineChart.pointLabel(88.275, unit: "lb"), "88.28 lb")
        XCTAssertEqual(TrendLineChart.pointLabel(68.94, unit: "in"), "68.94 in")
        XCTAssertEqual(TrendLineChart.pointLabel(18.25, unit: "%"), "18.3%")
        XCTAssertEqual(TrendLineChart.pointLabel(-1.25, unit: "kg"), "-1.3 kg")
    }

    func testMarkerDensityBoundaryAndEmptySamples() {
        XCTAssertEqual(TrendChartDrawing.markerIndices(count: 0), [])
        XCTAssertEqual(TrendChartDrawing.markerIndices(count: 1), [])
        XCTAssertEqual(TrendChartDrawing.markerIndices(count: 2), [0, 1])
        XCTAssertEqual(TrendChartDrawing.markerIndices(count: 8), Array(0..<8))
        XCTAssertEqual(TrendChartDrawing.markerIndices(count: 9), [8])
        XCTAssertEqual(TrendChartDrawing.markerIndices(count: 100), [99])
    }

    func testSnapUsesActualXSpacingAndClampsAtEnds() {
        XCTAssertNil(TrendChartDrawing.nearest(positions: [], x: 0))
        let positions: [CGFloat] = [0, 10, 100]
        XCTAssertEqual(TrendChartDrawing.nearest(positions: positions, x: 20), 1)
        XCTAssertEqual(TrendChartDrawing.nearest(positions: positions, x: -10), 0)
        XCTAssertEqual(TrendChartDrawing.nearest(positions: positions, x: 110), 2)
        XCTAssertEqual(TrendChartDrawing.nearest(positions: positions, x: 55), 1)
        XCTAssertEqual(TrendChartDrawing.nearest(positions: [0, 0, 100], x: 0), 0)
    }

    func testBubbleStaysWithinPlotIncludingNarrowPlot() {
        XCTAssertEqual(TrendChartDrawing.bubbleOrigin(pointX: 5, bubbleWidth: 80, plotWidth: 200), 0)
        XCTAssertEqual(TrendChartDrawing.bubbleOrigin(pointX: 100, bubbleWidth: 80, plotWidth: 200), 60)
        XCTAssertEqual(TrendChartDrawing.bubbleOrigin(pointX: 195, bubbleWidth: 80, plotWidth: 200), 120)
        XCTAssertEqual(TrendChartDrawing.bubbleOrigin(pointX: 10, bubbleWidth: 80, plotWidth: 40), 0)
    }

    func testSummaryAndBubbleUseLocalizedDatesAndFormattedQuantities() {
        let samples = [
            TrendChartSample(date: Date(timeIntervalSince1970: 1_700_000_000), value: 40.24),
            TrendChartSample(date: Date(timeIntervalSince1970: 1_701_000_000), value: 60),
            TrendChartSample(date: Date(timeIntervalSince1970: 1_702_000_000), value: 50.5),
        ]
        for language in ["zh-Hans", "en"] {
            let locale = Locale(identifier: language)
            let first = DateTextFormatting.string(from: samples[0].date, style: .monthDay, locale: locale)
            let last = DateTextFormatting.string(from: samples[2].date, style: .monthDay, locale: locale)
            let expected =
                language == "en"
                ? "\(first) to \(last); min 40.2 kg; max 60 kg; latest 50.5 kg"
                : "\(first)至\(last)；最小值 40.2 kg；最大值 60 kg；最新值 50.5 kg"
            XCTAssertEqual(TrendChartDrawing.summary(samples, unit: "kg", locale: locale), expected)
            XCTAssertEqual(
                TrendChartDrawing.bubbleText(samples[0], unit: "kg", locale: locale), "\(first) · 40.2 kg")
            XCTAssertEqual(
                TrendChartDrawing.summary([], unit: "kg", locale: locale),
                language == "en" ? "No trend data" : "暂无趋势数据")
            XCTAssertEqual(
                TrendChartDrawing.summary([samples[0]], unit: "%", locale: locale),
                language == "en"
                    ? "\(first) to \(first); min 40.2%; max 40.2%; latest 40.2%"
                    : "\(first)至\(first)；最小值 40.2%；最大值 40.2%；最新值 40.2%")
        }
    }
}

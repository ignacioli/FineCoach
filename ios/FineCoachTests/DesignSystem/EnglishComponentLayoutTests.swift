import SwiftUI
import UIKit
import XCTest

@testable import FineCoach

/// Default-size English width. The page sample is a 375pt phone minus the
/// page inset (`space.4` on each side). Maximum Dynamic Type is not asserted
/// here: the `Text` font overload follows the system content size, so a
/// SwiftUI `dynamicTypeSize` override does not change these measurements.
@MainActor
final class EnglishComponentLayoutTests: XCTestCase {
    private let phoneWidth: CGFloat = 375
    /// Content column inside the page margin. Segment controls sit in that column.
    private var pageContentWidth: CGFloat { phoneWidth - FCPrimitives.space4 * 2 }

    private func size<V: View>(_ view: V, width: CGFloat, language: String = "en") -> CGSize {
        let host = UIHostingController(
            rootView: view.environment(\.locale, Locale(identifier: language)))
        return host.sizeThatFits(in: CGSize(width: width, height: .greatestFiniteMagnitude))
    }

    private func options(_ titles: [String]) -> [FCSegmentedSwitch.Option] {
        titles.enumerated().map { .init(id: String($0.offset), title: $0.element) }
    }

    private func segments(_ titles: [String], language: String = "en", available: CGFloat? = nil) -> CGSize {
        size(
            FCSegmentedSwitch(options: options(titles), selection: .constant("0")),
            width: available ?? pageContentWidth,
            language: language)
    }

    /// The segment branch is `fixedSize`, so a wider proposal does not stretch it.
    /// The chip branch is a flow layout that adopts the proposed width.
    private func assertSegmentBranch(
        _ titles: [String], language: String = "en", file: StaticString = #filePath, line: UInt = #line
    ) {
        let fitted = segments(titles, language: language)
        let wide = segments(titles, language: language, available: pageContentWidth * 2)
        XCTAssertLessThanOrEqual(fitted.width, pageContentWidth, file: file, line: line)
        XCTAssertLessThan(fitted.width, pageContentWidth - 1, file: file, line: line)
        XCTAssertEqual(fitted.width, wide.width, accuracy: 1, file: file, line: line)
        XCTAssertEqual(fitted.height, wide.height, accuracy: 1, file: file, line: line)
    }

    private func assertChipBranch(
        _ titles: [String], file: StaticString = #filePath, line: UInt = #line
    ) {
        let fitted = segments(titles)
        let wide = segments(titles, available: pageContentWidth * 2)
        XCTAssertEqual(fitted.width, pageContentWidth, accuracy: 1, file: file, line: line)
        XCTAssertGreaterThan(wide.width, fitted.width + 1, file: file, line: line)
    }

    func testChineseSegmentsMatchTheShortSingleLineReference() {
        let reference = segments(["今日", "学员"], language: "zh-Hans")
        assertSegmentBranch(["今日", "学员"], language: "zh-Hans")
        for titles in [["扣减", "返还"], ["重量", "次数", "容量", "估算 1RM"], ["kg", "lb"]] {
            let measured = segments(titles, language: "zh-Hans")
            assertSegmentBranch(titles, language: "zh-Hans")
            XCTAssertEqual(measured.height, reference.height, accuracy: 1)
        }
    }

    func testEnglishSegmentsThatFitStayOnTheChineseSingleLine() {
        let reference = segments(["今日", "学员"], language: "zh-Hans")
        for titles in [
            ["Today", "Students"], ["Deduct", "Return"], ["kg", "lb"],
            ["Weight", "Reps", "Volume", "Est. 1RM"],
        ] {
            let measured = segments(titles)
            assertSegmentBranch(titles)
            XCTAssertEqual(measured.height, reference.height, accuracy: 1)
        }
    }

    func testEnglishSegmentsThatDoNotFitUseATallerChipFallback() {
        let reference = segments(["今日", "学员"], language: "zh-Hans")
        let titles = [
            "Estimated one-rep maximum", "Completed repetitions", "Training volume", "Body weight trend",
        ]
        let measured = segments(titles)
        assertChipBranch(titles)
        XCTAssertGreaterThan(measured.height, reference.height)
    }

    func testLongEnglishChipWrapsWithoutExceeding375() {
        let reference = size(FCFilterChip(title: "全部", isSelected: true) {}, width: phoneWidth, language: "zh-Hans")
        let shortEnglish = size(FCFilterChip(title: "All", isSelected: false) {}, width: phoneWidth)
        XCTAssertLessThanOrEqual(reference.width, phoneWidth)
        XCTAssertLessThanOrEqual(shortEnglish.width, phoneWidth)
        XCTAssertEqual(shortEnglish.height, reference.height, accuracy: 1)

        let longTitle = String(repeating: "Plate-loaded strength training equipment ", count: 6)
        let longChip = size(FCFilterChip(title: longTitle, isSelected: true) {}, width: phoneWidth)
        XCTAssertLessThanOrEqual(longChip.width, phoneWidth)
        XCTAssertGreaterThan(longChip.height, reference.height)

        let flow = size(
            FCFlowLayout(horizontalSpacing: FCPrimitives.space2, verticalSpacing: FCPrimitives.space2) {
                FCFilterChip(title: longTitle, isSelected: true) {}
                FCFilterChip(title: "All", isSelected: false) {}
            }, width: phoneWidth)
        XCTAssertLessThanOrEqual(flow.width, phoneWidth)
        XCTAssertGreaterThanOrEqual(flow.height, longChip.height)
    }

    func testSetRowKeepsShortChineseOnOneLineAndStacksLongEnglish() {
        let reference = size(
            FCSetRow(title: "第 1 组", value: "80 kg × 5", state: .pending), width: phoneWidth, language: "zh-Hans")
        let shorter = size(FCSetRow(title: "1", value: "1", state: .pending), width: phoneWidth, language: "zh-Hans")
        XCTAssertLessThanOrEqual(reference.width, phoneWidth)
        XCTAssertLessThanOrEqual(shorter.width, phoneWidth)
        XCTAssertEqual(reference.height, shorter.height, accuracy: 1)

        let row = size(
            FCSetRow(
                title: "Set 12", value: "123,456.5 kg × 120", state: .completed,
                isNewRecord: true, onEdit: {}),
            width: phoneWidth)
        XCTAssertLessThanOrEqual(row.width, phoneWidth)
        XCTAssertGreaterThan(row.height, reference.height)
    }

    func testShortChineseSetValueStaysUnscaledAndStatusReachesTheRowEdge() {
        let value = "80 kg × 5"
        let placed = placedFrames(
            FCSetRow(title: "第 1 组", value: value, state: .pending), value: value, width: phoneWidth)
        XCTAssertNotNil(placed.valueWidth)
        XCTAssertNotNil(placed.idealWidth)
        XCTAssertNotNil(placed.confirmWidth)
        XCTAssertNotNil(placed.statusMaxX)
        XCTAssertNotNil(placed.rowWidth)
        XCTAssertEqual(placed.confirmWidth ?? 0, 44, accuracy: 1)
        XCTAssertEqual(placed.valueWidth ?? 0, placed.idealWidth ?? -1, accuracy: 1)
        XCTAssertEqual(placed.statusMaxX ?? 0, placed.rowWidth ?? -1, accuracy: 1)
    }

    private final class PlacedFrames {
        var confirmWidth: CGFloat?
        var valueWidth: CGFloat?
        var idealWidth: CGFloat?
        var statusMaxX: CGFloat?
        var rowWidth: CGFloat?
    }

    private struct FrameSink: UIViewRepresentable {
        let confirmWidth: CGFloat?
        let valueWidth: CGFloat?
        let statusMaxX: CGFloat?
        let rowWidth: CGFloat
        let frames: PlacedFrames

        func makeUIView(context: Context) -> UIView {
            let view = UIView(frame: .zero)
            view.isUserInteractionEnabled = false
            return view
        }

        func updateUIView(_ uiView: UIView, context: Context) {
            frames.confirmWidth = confirmWidth
            frames.valueWidth = valueWidth
            frames.statusMaxX = statusMaxX
            frames.rowWidth = rowWidth
        }
    }

    /// Writes the standalone value's width. Same window as the row, so both
    /// texts follow the simulator's content-size category.
    private struct IdealWidthSink: UIViewRepresentable {
        let width: CGFloat
        let frames: PlacedFrames

        func makeUIView(context: Context) -> UIView {
            let view = UIView(frame: .zero)
            view.isUserInteractionEnabled = false
            return view
        }

        func updateUIView(_ uiView: UIView, context: Context) {
            frames.idealWidth = width
        }
    }

    private struct RowProbe: View {
        let value: String
        let row: FCSetRow
        let frames: PlacedFrames
        /// `Text.fcFont` bakes `UIFontMetrics` when the `Text` is created.
        /// Building the probe before the host is in the window locks the
        /// default size, while the row is created again under the window.
        @State private var inWindow = false

        var body: some View {
            VStack(alignment: .leading, spacing: 0) {
                row
                    .backgroundPreferenceValue(FCSetRowFrameKey.self) { anchors in
                        GeometryReader { proxy in
                            FrameSink(
                                confirmWidth: anchors[.confirm].map { proxy[$0].width },
                                valueWidth: anchors[.value].map { proxy[$0].width },
                                statusMaxX: anchors[.status].map { proxy[$0].maxX },
                                rowWidth: proxy.size.width,
                                frames: frames)
                        }
                    }
                if inWindow {
                    Text(value)
                        .fcFont(.body)
                        .lineLimit(1)
                        .fixedSize()
                        .background {
                            GeometryReader { proxy in
                                IdealWidthSink(width: proxy.size.width, frames: frames)
                            }
                        }
                }
            }
            .environment(\.locale, Locale(identifier: "zh-Hans"))
            .onAppear { inWindow = true }
        }
    }

    private func placedFrames(_ row: FCSetRow, value: String, width: CGFloat) -> PlacedFrames {
        let frames = PlacedFrames()
        let host = UIHostingController(rootView: RowProbe(value: value, row: row, frames: frames))
        host.safeAreaRegions = []
        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: width, height: 160))
        window.rootViewController = host
        window.isHidden = false
        host.view.frame = window.bounds
        host.beginAppearanceTransition(true, animated: false)
        window.layoutIfNeeded()
        host.endAppearanceTransition()
        window.layoutIfNeeded()
        RunLoop.current.run(until: Date(timeIntervalSinceNow: 0.2))
        window.isHidden = true
        return frames
    }
}

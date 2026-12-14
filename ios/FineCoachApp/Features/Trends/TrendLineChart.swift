import Charts
import SwiftUI
import UIKit

/// The per-exercise trend line (M1 训练趋势 and the archive viewer's M2-15 share it). It takes
/// the trend points and a closure that reads the plotted value, so it knows nothing about
/// where the points came from (Coach history or an archive).
struct TrendLineChart: View {
    let points: [Comparison.SetTrendPoint]
    let metricLabel: String
    let unit: String
    let dashed: Bool
    let value: (Comparison.SetTrendPoint) -> Double?

    @Environment(\.locale) private var locale
    @State private var selectedIndex: Int?

    private var samples: [TrendChartSample] {
        points.compactMap { point in
            guard let number = value(point), number.isFinite else { return nil }
            return TrendChartSample(date: point.completedAtUTC, value: number)
        }
    }

    var body: some View {
        let samples = samples
        let markers = TrendChartDrawing.markerIndices(count: samples.count)
        // Fit the Y axis to the data so the line fills the plot; the area ends at the plot's bottom edge.
        let low = samples.map(\.value).min() ?? 0
        let rawHigh = samples.map(\.value).max() ?? 1
        let high = rawHigh > low ? rawHigh : low + 1
        Chart {
            ForEach(samples.indices, id: \.self) { index in
                let sample = samples[index]
                AreaMark(
                    x: .value("date", sample.date),
                    yStart: .value(metricLabel, low),
                    yEnd: .value(metricLabel, sample.value)
                )
                .foregroundStyle(FCSemanticColors.chartLine.opacity(FCPrimitives.chartAreaOpacity))
            }
            ForEach(samples.indices, id: \.self) { index in
                let sample = samples[index]
                LineMark(
                    x: .value("date", sample.date),
                    y: .value(metricLabel, sample.value)
                )
                .foregroundStyle(FCSemanticColors.chartLine)
                .lineStyle(
                    StrokeStyle(
                        lineWidth: FCPrimitives.chartLineWidth,
                        dash: dashed ? [FCPrimitives.space1, FCPrimitives.space1] : []))
            }
            ForEach(markers, id: \.self) { index in
                PointMark(
                    x: .value("date", samples[index].date),
                    y: .value(metricLabel, samples[index].value)
                )
                .symbol {
                    Circle().fill(FCSemanticColors.chartLine).frame(
                        width: FCPrimitives.chartMarkerDiameter, height: FCPrimitives.chartMarkerDiameter)
                }
            }
        }
        .foregroundStyle(FCSemanticColors.textPrimary)
        .chartXAxis {
            AxisMarks {
                AxisGridLine()
                AxisTick()
                AxisValueLabel().foregroundStyle(FCSemanticColors.textPrimary)
            }
        }
        .chartYAxis {
            AxisMarks {
                AxisGridLine()
                AxisTick()
                AxisValueLabel().foregroundStyle(FCSemanticColors.textPrimary)
            }
        }
        .chartYScale(domain: low...high)
        .chartOverlay { proxy in
            GeometryReader { geometry in
                if let anchor = proxy.plotFrame {
                    let frame = geometry[anchor]
                    let positions = samples.map { proxy.position(forX: $0.date) ?? 0 }
                    let selected = selectedIndex.flatMap { samples.indices.contains($0) ? $0 : nil }
                    ZStack(alignment: .topLeading) {
                        if let selected, let y = proxy.position(forY: samples[selected].value) {
                            Path { path in
                                let x = frame.minX + positions[selected]
                                path.move(to: CGPoint(x: x, y: frame.minY))
                                path.addLine(to: CGPoint(x: x, y: frame.maxY))
                            }
                            .stroke(FCSemanticColors.textSecondary, lineWidth: FCPrimitives.chartReferenceWidth)
                            Circle()
                                .fill(FCSemanticColors.surfacePage)
                                .overlay {
                                    Circle().stroke(
                                        FCSemanticColors.chartLine, lineWidth: FCPrimitives.chartLineWidth)
                                }
                                .frame(
                                    width: FCPrimitives.chartInspectionDiameter,
                                    height: FCPrimitives.chartInspectionDiameter
                                )
                                .position(x: frame.minX + positions[selected], y: frame.minY + y)
                        }
                        TrendChartHeaderLayout(pointX: selected.map { positions[$0] }) {
                            if let selected {
                                Text(TrendChartDrawing.bubbleText(samples[selected], unit: unit, locale: locale))
                                    .fcFont(.sectionLabel)
                                    .foregroundStyle(FCSemanticColors.actionOn)
                                    .lineLimit(1)
                                    .padding(.horizontal, FCPrimitives.space2)
                                    .frame(height: FCPrimitives.space6)
                                    .background(FCSemanticColors.actionPrimary)
                                    .clipShape(RoundedRectangle(cornerRadius: FCPrimitives.radiusSm))
                            } else if let maximum = samples.map(\.value).max() {
                                Text(Self.pointLabel(maximum, unit: unit))
                                    .fcFont(.caption)
                                    .foregroundStyle(FCSemanticColors.textSecondary)
                            }
                        }
                        .frame(width: frame.width, height: FCPrimitives.space6)
                        .position(x: frame.midX, y: frame.minY - FCPrimitives.space6 / 2)
                        Rectangle().fill(.clear)
                            .frame(width: frame.width, height: frame.height)
                            .contentShape(Rectangle())
                            .gesture(
                                TrendInspectionGesture { location in
                                    selectedIndex = location.flatMap {
                                        TrendChartDrawing.nearest(positions: positions, x: $0.x)
                                    }
                                }
                            )
                            .position(x: frame.midX, y: frame.midY)
                    }
                }
            }
        }
        .frame(height: 200)
        .padding(.top, FCPrimitives.space6)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(TrendChartDrawing.summary(samples, unit: unit, locale: locale))
        .accessibilityIdentifier("trend.chart")
        .onChange(of: samples) { selectedIndex = nil }
        .onDisappear { selectedIndex = nil }
    }

    /// Quantity text shared by chart inspection, summaries and adjacent rows: at most 1 decimal place
    /// for metric units, and 2 for converted imperial units,
    /// with a whole number never showing a trailing ".0" (e.g. "40 kg", not
    /// "40.0 kg", but "40.5 kg" stays as-is).
    static func pointLabel(_ value: Double, unit: String) -> String {
        var input = Decimal(string: String(value), locale: Locale(identifier: "en_US_POSIX")) ?? Decimal(value)
        var rounded = Decimal()
        NSDecimalRound(&rounded, &input, ["lb", "in"].contains(unit) ? 2 : 1, .plain)
        let text = NSDecimalNumber(decimal: rounded).stringValue
        return TrainingSetDisplayFormatting.quantity(text, unit: unit)
    }
}

struct TrendChartSample: Equatable {
    let date: Date
    let value: Double
}

enum TrendChartDrawing {
    static func markerIndices(count: Int) -> [Int] {
        guard count >= 2 else { return [] }
        return count <= 8 ? Array(0..<count) : [count - 1]
    }

    /// Compare rendered x positions, preserving irregular date spacing and the first point on ties.
    static func nearest(positions: [CGFloat], x: CGFloat) -> Int? {
        positions.indices.min { abs(positions[$0] - x) < abs(positions[$1] - x) }
    }

    static func bubbleOrigin(pointX: CGFloat, bubbleWidth: CGFloat, plotWidth: CGFloat) -> CGFloat {
        min(max(0, pointX - bubbleWidth / 2), max(0, plotWidth - bubbleWidth))
    }

    static func bubbleText(_ sample: TrendChartSample, unit: String, locale: Locale) -> String {
        let date = DateTextFormatting.string(from: sample.date, style: .monthDay, locale: locale)
        return "\(date) · \(TrendLineChart.pointLabel(sample.value, unit: unit))"
    }

    static func summary(_ samples: [TrendChartSample], unit: String, locale: Locale) -> String {
        guard let first = samples.first, let last = samples.last,
            let low = samples.map(\.value).min(), let high = samples.map(\.value).max()
        else { return LocalizedFormatting.text("trends.chart.emptySummary", locale: locale) }
        return LocalizedFormatting.format(
            "trends.chart.summary", locale: locale,
            DateTextFormatting.string(from: first.date, style: .monthDay, locale: locale),
            DateTextFormatting.string(from: last.date, style: .monthDay, locale: locale),
            TrendLineChart.pointLabel(low, unit: unit), TrendLineChart.pointLabel(high, unit: unit),
            TrendLineChart.pointLabel(last.value, unit: unit))
    }
}

/// Measure the actual localized bubble before clamping it inside the plot.
private struct TrendChartHeaderLayout: Layout {
    let pointX: CGFloat?

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        CGSize(width: proposal.width ?? 0, height: FCPrimitives.space6)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        guard let view = subviews.first else { return }
        let size = view.sizeThatFits(ProposedViewSize(width: bounds.width, height: bounds.height))
        let x =
            pointX.map {
                TrendChartDrawing.bubbleOrigin(pointX: $0, bubbleWidth: size.width, plotWidth: bounds.width)
            } ?? 0
        view.place(
            at: CGPoint(x: bounds.minX + x, y: bounds.midY), anchor: .leading,
            proposal: ProposedViewSize(size))
    }
}

/// The recognizer remains possible until a hold or horizontal movement, failing early for page scrolling.
private struct TrendInspectionGesture: UIGestureRecognizerRepresentable {
    let onChange: (CGPoint?) -> Void

    func makeUIGestureRecognizer(context: Context) -> TrendInspectionRecognizer {
        TrendInspectionRecognizer()
    }

    func handleUIGestureRecognizerAction(_ recognizer: TrendInspectionRecognizer, context: Context) {
        switch recognizer.state {
        case .began, .changed: onChange(context.converter.localLocation)
        default: onChange(nil)
        }
    }
}

private final class TrendInspectionRecognizer: UIGestureRecognizer {
    private var start: CGPoint = .zero
    private var hold: Task<Void, Never>?
    private let defaults = UILongPressGestureRecognizer()

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent) {
        guard touches.count == 1, let touch = touches.first else {
            state = .failed
            return
        }
        start = touch.location(in: view)
        hold = Task { @MainActor [weak self] in
            guard let self else { return }
            do { try await Task.sleep(for: .seconds(defaults.minimumPressDuration)) } catch { return }
            if state == .possible { state = .began }
        }
    }

    override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent) {
        guard let touch = touches.first else { return }
        if state == .possible {
            let location = touch.location(in: view)
            let dx = abs(location.x - start.x)
            let dy = abs(location.y - start.y)
            if dy > defaults.allowableMovement && dy >= dx {
                hold?.cancel()
                state = .failed
            } else if dx > defaults.allowableMovement {
                hold?.cancel()
                state = .began
            }
        } else if state == .began || state == .changed {
            state = .changed
        }
    }

    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent) {
        hold?.cancel()
        state = state == .possible ? .failed : .ended
    }

    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent) {
        hold?.cancel()
        state = state == .possible ? .failed : .cancelled
    }

    override func reset() {
        hold?.cancel()
        hold = nil
        super.reset()
    }
}

/// The 「辅助器械 · 配重下降 = 进步」 capsule shown above an assisted-load exercise's trend
/// (M1B-FR-028). M1 训练趋势 and the archive viewer's M2-15 share it so both look the same.
struct AssistedLoadBadge: View {
    var body: some View {
        Text(String(localized: "trends.assistedBadge"))
            .fcFont(.sectionLabel)
            .padding(.horizontal, FCPrimitives.space2)
            .padding(.vertical, FCPrimitives.space1)
            .background(FCSemanticColors.surfaceSelected)
            .foregroundStyle(FCSemanticColors.statusWarning)
            .clipShape(Capsule())
            .accessibilityIdentifier(FCAccessibilityID.trendsAssistedBadge)
    }
}

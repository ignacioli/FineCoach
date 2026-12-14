import SwiftUI

public struct FCSetRow: View {
    public enum State: String, Sendable {
        case draft = "草稿"
        case pending = "待完成"
        case completed = "已完成"

        var displayName: String {
            switch self {
            case .draft: return String(localized: "designSystem.setRow.state.draft")
            case .pending: return String(localized: "designSystem.setRow.state.pending")
            case .completed: return String(localized: "designSystem.setRow.state.completed")
            }
        }

        /// Draft and pending sets are not yet recorded and can still be
        /// confirmed directly from the row (M1-A fix: explicit per-row
        /// addressing instead of implicitly operating on the last set).
        var isConfirmable: Bool {
            self != .completed
        }
    }

    private let title: String
    private let value: String
    private let state: State
    private let isNewRecord: Bool
    private let newRecordIdentifier: String?
    private let onConfirm: (() -> Void)?
    private let onEdit: (() -> Void)?
    private let onUndo: (() -> Void)?
    /// A page-issued playback token for the new-record value float (README
    /// §14.4, Penpot D-a3). `nil` means this row has nothing to play; a new
    /// value plays once. The row never derives it from its own state, because
    /// the primary confirm path inserts an already-completed row.
    private let recordFloatSequence: Int?
    private let recordFloatDistance: CGFloat
    private let recordFloatDuration: Double

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// The sequence this row instance already played, so a List reuse or a
    /// re-appearance within the same playback window cannot replay it.
    @State private var playedRecordFloatSequence: Int?
    @State private var isFloating = false
    @State private var floatProgress: CGFloat = 0

    public init(
        title: String,
        value: String,
        state: State,
        isNewRecord: Bool = false,
        newRecordIdentifier: String? = nil,
        onConfirm: (() -> Void)? = nil,
        onEdit: (() -> Void)? = nil,
        onUndo: (() -> Void)? = nil
    ) {
        self.init(
            title: title,
            value: value,
            state: state,
            isNewRecord: isNewRecord,
            newRecordIdentifier: newRecordIdentifier,
            onConfirm: onConfirm,
            onEdit: onEdit,
            onUndo: onUndo,
            recordFloatSequence: nil,
            recordFloatDistance: FCMotion.recordFloatDistance,
            recordFloatDuration: FCMotion.durationEmphasis
        )
    }

    /// Internal because the motion tokens are internal (§14 is the token
    /// source; `components.md` is not edited, so the tokens are not public).
    /// Production callers use the defaults above -- `space6` and `emphasis`,
    /// i.e. candidate D; only the DEBUG motion test bench overrides them.
    init(
        title: String,
        value: String,
        state: State,
        isNewRecord: Bool = false,
        newRecordIdentifier: String? = nil,
        onConfirm: (() -> Void)? = nil,
        onEdit: (() -> Void)? = nil,
        onUndo: (() -> Void)? = nil,
        recordFloatSequence: Int?,
        recordFloatDistance: CGFloat,
        recordFloatDuration: Double
    ) {
        self.title = title
        self.value = value
        self.state = state
        self.isNewRecord = isNewRecord && state == .completed
        self.newRecordIdentifier = newRecordIdentifier
        self.onConfirm = onConfirm
        self.onEdit = onEdit
        self.onUndo = onUndo
        self.recordFloatSequence = recordFloatSequence
        self.recordFloatDistance = recordFloatDistance
        self.recordFloatDuration = recordFloatDuration
    }

    public var body: some View {
        HStack(spacing: FCPrimitives.space2) {
            confirmControl
                .anchorPreference(key: FCSetRowFrameKey.self, value: .bounds) { [.confirm: $0] }
            // The one-line candidate's fit width is the text, with the value
            // allowed down to 0.8. A wider proposal is reported back so the
            // status stays on the row's trailing edge and the value scales
            // only when the placed slot is shorter than its ideal width.
            ViewThatFits(in: .horizontal) {
                OneLineSetCluster(spacing: FCPrimitives.space2) {
                    titleAndBadge
                    editable(valueLabel(wraps: false))
                        .anchorPreference(key: FCSetRowFrameKey.self, value: .bounds) { [.value: $0] }
                    status
                        .fixedSize(horizontal: true, vertical: true)
                        .anchorPreference(key: FCSetRowFrameKey.self, value: .bounds) { [.status: $0] }
                }
                stackedCluster
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            editControl
        }
        .padding(.vertical, FCPrimitives.space2)
        .frame(minHeight: 44)
        // The float is driven by a page-issued sequence, not by a row state
        // transition or `.onAppear` (D1/D2: the confirmed row is often born
        // already completed). Reduce Motion still consumes the token, so a
        // later re-appearance cannot play it.
        .task(id: recordFloatSequence) {
            guard let recordFloatSequence else { return }
            playRecordFloat(sequence: recordFloatSequence)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(accessibilityText))
        .accessibilityHint(state.isConfirmable ? Text(String(localized: "session.set.confirmHint")) : Text(""))
        .accessibilityAction {
            onConfirm?()
        }
        .accessibilityAction(named: Text(String(localized: "session.set.editAction"))) {
            onEdit?()
        }
        .accessibilityActions {
            if let onUndo {
                Button(String(localized: "session.action.undo"), action: onUndo)
            }
        }

    }

    /// Title and badge stay on one line when they fit, otherwise the badge
    /// drops under the title. The one-line title is fixed in both axes: a
    /// horizontally flexible title reports an unbounded ideal width and makes
    /// `ViewThatFits` discard this branch. The long-press stays on this block
    /// and the value, not on confirm, status, or edit.
    private var titleAndBadge: some View {
        editable(
            ViewThatFits(in: .horizontal) {
                HStack(spacing: FCPrimitives.space2) {
                    rowTitle(wraps: false)
                    recordBadge
                }
                .fixedSize(horizontal: true, vertical: false)
                VStack(alignment: .leading, spacing: FCPrimitives.space1) {
                    rowTitle(wraps: true)
                    recordBadge
                }
            }
        )
    }

    private var stackedCluster: some View {
        VStack(alignment: .leading, spacing: FCPrimitives.space1) {
            HStack(alignment: .firstTextBaseline, spacing: FCPrimitives.space2) {
                FCFlowLayout(horizontalSpacing: FCPrimitives.space2, verticalSpacing: FCPrimitives.space1) {
                    editable(rowTitle(wraps: true))
                    recordBadge
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                status.fixedSize(horizontal: true, vertical: true)
            }
            editable(valueLabel(wraps: true))
                .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private func editable<V: View>(_ view: V) -> some View {
        view
            .contentShape(Rectangle())
            .onLongPressGesture(minimumDuration: 0.5) { onEdit?() }
    }

    @ViewBuilder
    private var status: some View {
        if let onUndo {
            FCLinkButton(title: String(localized: "session.action.undo"), action: onUndo)
        } else {
            Text(verbatim: state.displayName)
                .fcFont(.callout, weight: .regular)
                .foregroundStyle(FCSemanticColors.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
        }
    }

    private var accessibilityText: String {
        [title, value, isNewRecord ? String(localized: "session.set.newRecord") : nil, state.displayName]
            .compactMap { $0 }.joined(separator: "，")
    }

    private func rowTitle(wraps: Bool) -> some View {
        Text(title)
            .fcFont(.body)
            .foregroundStyle(state == .completed ? FCSemanticColors.textPrimary : FCSemanticColors.textSecondary)
            .fixedSize(horizontal: !wraps, vertical: true)
    }

    @ViewBuilder
    private var recordBadge: some View {
        if isNewRecord {
            FCNewRecordBadge()
                .accessibilityIdentifier(newRecordIdentifier ?? "")
        }
    }

    /// The circle stays in one place so the 0.2s stroke-to-check transition
    /// can run. The clear button is only there while the set can still be
    /// confirmed.
    private var confirmControl: some View {
        ZStack {
            FCSetStateCircle(circleState)
            if state.isConfirmable {
                Button {
                    onConfirm?()
                } label: {
                    Color.clear
                        .frame(minWidth: 44, minHeight: 44)
                        .contentShape(Rectangle())
                }
                .accessibilityHidden(true)
            }
        }
        .frame(minWidth: 44, minHeight: 44)
        // minWidth alone is flexible, so the row's expanding cluster splits the
        // leftover width with this control and the value slot shrinks.
        .fixedSize(horizontal: true, vertical: false)
    }

    /// The value and, while a float is playing, its decorative copy: same
    /// font, same colour, lifted `recordFloatDistance` and faded `1 → 0`
    /// (README §14.4; Penpot D-a3). Being an overlay, the copy changes no
    /// layout, keeps the row height, cannot be tapped, and is hidden from
    /// accessibility so the row still reads 「…，新纪录，…」.
    private func valueLabel(wraps: Bool) -> some View {
        Text(value)
            .fcFont(.body)
            .foregroundStyle(FCSemanticColors.textPrimary)
            .lineLimit(wraps ? nil : 1)
            .minimumScaleFactor(wraps ? 1 : 0.8)
            .overlay {
                if isFloating {
                    Text(value)
                        .fcFont(.body)
                        .foregroundStyle(FCSemanticColors.textPrimary)
                        .lineLimit(wraps ? nil : 1)
                        .minimumScaleFactor(wraps ? 1 : 0.8)
                        .offset(y: -recordFloatDistance * floatProgress)
                        .opacity(Double(1 - floatProgress))
                        .allowsHitTesting(false)
                        .accessibilityHidden(true)
                }
            }
    }

    private func playRecordFloat(sequence: Int) {
        guard playedRecordFloatSequence != sequence else { return }
        playedRecordFloatSequence = sequence
        guard !reduceMotion else { return }
        floatProgress = 0
        isFloating = true
        withAnimation(FCMotion.curveStandard(duration: recordFloatDuration)) {
            floatProgress = 1
        } completion: {
            isFloating = false
            floatProgress = 0
        }
    }

    private var circleState: FCSetStateCircle.State {
        switch state {
        case .draft: return .draft
        case .pending: return .pending
        case .completed: return .completed
        }
    }

    @ViewBuilder
    private var editControl: some View {
        if let onEdit {
            Button(action: onEdit) {
                Image(systemName: "pencil")
                    .foregroundStyle(FCSemanticColors.textSecondary)
                    .frame(minWidth: 44, minHeight: 44)
            }
            .accessibilityHidden(true)
        }
    }
}

/// One-line title, value, and status. The width `ViewThatFits` uses to accept
/// this branch is the text plus one gap, with the value allowed to shrink to
/// 0.8. When the parent offers a wider finite width, this layout reports that
/// width so placement fills the row: status stays on the trailing edge and the
/// value keeps its ideal width beside it. The value shrinks only when the
/// placed bounds are actually shorter than that ideal width. A greedy `Spacer`
/// cannot be used here: its ideal width is unbounded and would make
/// `ViewThatFits` discard this branch.
private struct OneLineSetCluster: Layout {
    let spacing: CGFloat
    /// Lowest scale at which the value may still stay on this line.
    private static let minimumValueScale: CGFloat = 0.8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        guard subviews.count == 3 else { return fallbackSize(proposal, subviews) }
        let title = subviews[0].sizeThatFits(.unspecified)
        let value = subviews[1].sizeThatFits(.unspecified)
        let status = subviews[2].sizeThatFits(.unspecified)
        let minimum =
            title.width + spacing + value.width * Self.minimumValueScale + spacing + status.width
        let height = max(title.height, value.height, status.height)
        let width: CGFloat
        if let proposed = proposal.width, proposed.isFinite {
            width = max(minimum, proposed)
        } else {
            width = minimum
        }
        return CGSize(width: width, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        guard subviews.count == 3 else {
            placeFallback(in: bounds, subviews: subviews)
            return
        }
        let title = subviews[0].sizeThatFits(.unspecified)
        let value = subviews[1].sizeThatFits(.unspecified)
        let status = subviews[2].sizeThatFits(.unspecified)
        let titleProposal = ProposedViewSize(width: title.width, height: title.height)
        let statusProposal = ProposedViewSize(width: status.width, height: status.height)
        let statusX = bounds.maxX - status.width
        let valueTrailing = statusX - spacing
        let valueLeading = bounds.minX + title.width + spacing
        let available = max(0, valueTrailing - valueLeading)
        // Full ideal width whenever the row has room; scale only to fill a short slot.
        let valueWidth = min(value.width, available)
        let valueProposal = ProposedViewSize(width: valueWidth, height: value.height)
        subviews[0].place(at: centered(title, x: bounds.minX, in: bounds), proposal: titleProposal)
        subviews[2].place(at: centered(status, x: statusX, in: bounds), proposal: statusProposal)
        subviews[1].place(
            at: centered(CGSize(width: valueWidth, height: value.height), x: valueTrailing - valueWidth, in: bounds),
            proposal: valueProposal)
    }

    private func centered(_ size: CGSize, x: CGFloat, in bounds: CGRect) -> CGPoint {
        CGPoint(x: x, y: bounds.midY - size.height / 2)
    }

    private func fallbackSize(_ proposal: ProposedViewSize, _ subviews: Subviews) -> CGSize {
        subviews.reduce(CGSize.zero) { partial, subview in
            let size = subview.sizeThatFits(proposal)
            return CGSize(width: partial.width + size.width, height: max(partial.height, size.height))
        }
    }

    private func placeFallback(in bounds: CGRect, subviews: Subviews) {
        var x = bounds.minX
        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            subview.place(at: CGPoint(x: x, y: bounds.minY), proposal: ProposedViewSize(size))
            x += size.width + spacing
        }
    }
}

enum FCSetRowFrameRole: Hashable {
    case confirm
    case value
    case status
}

/// Frames of the one-line value and status, in the row's coordinate space.
/// The layout test reads these; they are not an accessibility identifier.
struct FCSetRowFrameKey: PreferenceKey {
    static var defaultValue: [FCSetRowFrameRole: Anchor<CGRect>] { [:] }

    static func reduce(
        value: inout [FCSetRowFrameRole: Anchor<CGRect>],
        nextValue: () -> [FCSetRowFrameRole: Anchor<CGRect>]
    ) {
        value.merge(nextValue(), uniquingKeysWith: { _, new in new })
    }
}

#if DEBUG
    #Preview {
        VStack {
            FCSetRow(
                title: String(localized: "designSystem.setRow.sampleFirstTitle"), value: "80 kg × 5", state: .pending)
            FCSetRow(
                title: String(localized: "designSystem.setRow.sampleSecondTitle"), value: "82.5 kg × 5",
                state: .completed, isNewRecord: true)
        }
    }
#endif

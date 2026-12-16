import SwiftUI

/// `DS-LIST-ROW` geometry (components.md §4.7), measured from M2-02a/02b/03:
/// the rows sit inside the page's own 16pt margins (no extra leading inset, so
/// titles start at the divider's x); a row is 52pt tall (+ the 1pt divider = a
/// 53pt pitch); a child row is indented by `space.4` and its divider starts at
/// the same indent.
enum FCListRowGeometry {
    static let minHeight: CGFloat = 52
    /// Row height in the archive viewer's 「紧凑」 list density (the 44pt hit-area minimum).
    static let compactMinHeight: CGFloat = 44
    static let indent: CGFloat = FCPrimitives.space4
}

/// The standard list row (§8 "列表行": left margin 16; main text `headline` or
/// `body`; meta text `caption` `text.secondary`; trailing `›`; rows separated
/// by a 1pt divider), with the M2 slots of `DS-LIST-ROW` (components.md §4.7):
/// a leading equipment icon slot, an indented sub-row, multi-line meta, a
/// trailing note, and a trailing `›` XOR selection circle.
///
/// The trailing accessory is chosen by the initializer, so `›` and the
/// selection circle can never appear together:
/// - `init(title:…showsDisclosure:action:)` — optional `›` (original API).
/// - `init(title:…isSelected:toggle:)` — selection circle; the whole row is
///   one tap target and reads `.isSelected`.
/// - `FCListRow.unavailable(title:…reason:)` — `text.disabled` title, the
///   reason as trailing note, no accessory, no action.
/// Group rows with a tri-state circle are `FCListGroupRow`.
public struct FCListRow: View {
    @Environment(\.fcCompactRows) private var isCompact

    public enum TitleStyle {
        case headline
        case body
    }

    /// The optional leading slot. `.equipmentSlot(nil)` reserves the 24×24
    /// space for a row that has no icon, so titles stay aligned.
    public enum Leading {
        case none
        case equipmentSlot(FCEquipmentIcon?)
    }

    private enum Interaction {
        case plain(showsDisclosure: Bool, action: (() -> Void)?)
        case selectable(isSelected: Bool, toggle: () -> Void)
        case unavailable(reason: String)
    }

    private let title: String
    private let titleStyle: TitleStyle
    private let subtitle: String?
    private let leading: Leading
    private let isIndented: Bool
    private let note: String?
    /// D-b/D-c "本节收获" action row: the shared 「新纪录」 badge after the title.
    /// The containing row still owns the accessible name.
    private let showsNewRecordBadge: Bool
    private let verticalContentPadding: CGFloat
    private let interaction: Interaction

    public init(
        title: String,
        titleStyle: TitleStyle = .body,
        subtitle: String? = nil,
        leading: Leading = .none,
        isIndented: Bool = false,
        note: String? = nil,
        showsDisclosure: Bool = true,
        showsNewRecordBadge: Bool = false,
        verticalContentPadding: CGFloat = 0,
        action: (() -> Void)? = nil
    ) {
        self.init(
            title: title, titleStyle: titleStyle, subtitle: subtitle, leading: leading,
            isIndented: isIndented, note: note, showsNewRecordBadge: showsNewRecordBadge,
            verticalContentPadding: verticalContentPadding,
            interaction: .plain(showsDisclosure: showsDisclosure, action: action)
        )
    }

    /// A row with a selection circle; tapping anywhere on the row calls `toggle`.
    public init(
        title: String,
        titleStyle: TitleStyle = .body,
        subtitle: String? = nil,
        leading: Leading = .none,
        isIndented: Bool = false,
        note: String? = nil,
        isSelected: Bool,
        toggle: @escaping () -> Void
    ) {
        self.init(
            title: title, titleStyle: titleStyle, subtitle: subtitle, leading: leading,
            isIndented: isIndented, note: note, showsNewRecordBadge: false,
            interaction: .selectable(isSelected: isSelected, toggle: toggle)
        )
    }

    /// An unavailable row: no circle, no `›`, no action; reads "title, reason".
    public static func unavailable(
        title: String,
        titleStyle: TitleStyle = .body,
        subtitle: String? = nil,
        leading: Leading = .none,
        isIndented: Bool = false,
        reason: String
    ) -> FCListRow {
        FCListRow(
            title: title, titleStyle: titleStyle, subtitle: subtitle, leading: leading,
            isIndented: isIndented, note: nil, showsNewRecordBadge: false,
            interaction: .unavailable(reason: reason)
        )
    }

    private init(
        title: String,
        titleStyle: TitleStyle,
        subtitle: String?,
        leading: Leading,
        isIndented: Bool,
        note: String?,
        showsNewRecordBadge: Bool,
        verticalContentPadding: CGFloat = 0,
        interaction: Interaction
    ) {
        self.title = title
        self.titleStyle = titleStyle
        self.subtitle = subtitle
        self.leading = leading
        self.isIndented = isIndented
        self.note = note
        self.showsNewRecordBadge = showsNewRecordBadge
        self.verticalContentPadding = verticalContentPadding
        self.interaction = interaction
    }

    public var body: some View {
        switch interaction {
        case .plain(_, let action?):
            Button(action: action) { content }
                .buttonStyle(.plain)
        case .selectable(let isSelected, let toggle):
            Button(action: toggle) { content }
                .buttonStyle(.plain)
                .accessibilityAddTraits(isSelected ? .isSelected : [])
        case .plain, .unavailable:
            content
        }
    }

    private var isUnavailable: Bool {
        if case .unavailable = interaction { return true }
        return false
    }

    private var trailingNote: String? {
        if case .unavailable(let reason) = interaction { return reason }
        return note
    }

    @ViewBuilder
    private var content: some View {
        if showsNewRecordBadge {
            rowContent.modifier(GainsRowAccessibility(label: accessibilityText))
        } else {
            rowContent.accessibilityElement(children: .combine)
        }
    }

    /// The row's drawn content, before its accessibility contract. A gains row
    /// names itself explicitly so the hidden 「新纪录」 badge is still read.
    private var rowContent: some View {
        HStack(spacing: FCPrimitives.space3) {
            if case .equipmentSlot(let icon) = leading {
                Group {
                    if let icon {
                        FCEquipmentIconView(icon)
                    } else {
                        Color.clear
                    }
                }
                .frame(width: 24, height: 24)
            }
            HStack(spacing: FCPrimitives.space2) {
                VStack(alignment: .leading, spacing: FCPrimitives.space1) {
                    titleLine
                    if let subtitle {
                        Text(subtitle)
                            .fcFont(.caption)
                            .foregroundStyle(FCSemanticColors.textSecondary)
                    }
                }
                .fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: FCPrimitives.space2)
                if let trailingNote {
                    Text(trailingNote)
                        .fcFont(.caption)
                        .foregroundStyle(FCSemanticColors.textSecondary)
                }
                accessory
            }
        }
        .padding(.leading, isIndented ? FCListRowGeometry.indent : 0)
        // Pad the content before applying the minimum, so title-only rows
        // retain the standard minimum while multiline rows grow naturally.
        .padding(.vertical, verticalContentPadding)
        .frame(
            maxWidth: .infinity,
            minHeight: isCompact ? FCListRowGeometry.compactMinHeight : FCListRowGeometry.minHeight
        )
        .contentShape(Rectangle())
    }

    /// Title, with the gains badge after it. At large Dynamic Type the badge
    /// moves under the title rather than squeezing the title or the value.
    @ViewBuilder
    private var titleLine: some View {
        if showsNewRecordBadge {
            ViewThatFits(in: .horizontal) {
                HStack(alignment: .firstTextBaseline, spacing: FCPrimitives.space2) {
                    titleText
                    FCNewRecordBadge()
                }
                .fixedSize(horizontal: true, vertical: false)
                VStack(alignment: .leading, spacing: FCPrimitives.space1) {
                    titleText
                    FCNewRecordBadge()
                }
            }
        } else {
            titleText
        }
    }

    private var titleText: some View {
        Text(title)
            .fcFont(titleStyle == .headline ? .headline : .body)
            .foregroundStyle(isUnavailable ? FCSemanticColors.textDisabled : FCSemanticColors.textPrimary)
    }

    private var accessibilityText: String {
        [title, subtitle, showsNewRecordBadge ? String(localized: "session.set.newRecord") : nil]
            .compactMap { $0 }.joined(separator: "，")
    }

    @ViewBuilder
    private var accessory: some View {
        switch interaction {
        case .plain(let showsDisclosure, _):
            if showsDisclosure {
                FCSymbol(.forward)
            }
        case .selectable(let isSelected, _):
            FCListSelectionCircle(isSelected ? .selected : .unselected)
        case .unavailable:
            EmptyView()
        }
    }
}

/// D-b/D-c: the gains row owns the accessible name, so the visually hidden
/// 「新纪录」 badge is still read after the action name (AC-D13).
private struct GainsRowAccessibility: ViewModifier {
    let label: String

    func body(content: Content) -> some View {
        content
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(Text(label))
    }
}

/// The exercise-library variant of `DS-LIST-ROW`: equipment icon, headline,
/// catalog subtitle, optional favorite mark, and disclosure. The row expands
/// to the container width so its caller can use the entire 52pt row as the
/// visible action target in both the library page and add-exercise sheet.
public struct FCExerciseLibraryRowLabel: View {
    public let entry: ExerciseLibraryEntry

    public init(entry: ExerciseLibraryEntry) {
        self.entry = entry
    }

    public var body: some View {
        HStack(spacing: FCPrimitives.space4) {
            if let icon = FCEquipmentIcon.icon(
                equipmentClass: entry.equipmentClass, primaryMuscleGroup: entry.primaryMuscleGroup)
            {
                FCEquipmentIconView(icon)
            }
            VStack(alignment: .leading, spacing: FCPrimitives.space1) {
                Text(entry.displayedName)
                    .fcFont(.headline)
                    .foregroundStyle(FCSemanticColors.textPrimary)
                Text(Self.subtitle(for: entry))
                    .fcFont(.caption)
                    .foregroundStyle(FCSemanticColors.textSecondary)
            }
            Spacer(minLength: FCPrimitives.space2)
            if entry.preference?.isFavorite == true {
                Image(systemName: "star.fill")
                    .foregroundStyle(FCSemanticColors.actionPrimary)
                    .accessibilityLabel(Text("exercise.library.favorite"))
            }
            FCSymbol(.forward)
        }
        .padding(.vertical, FCPrimitives.space3)
        .frame(maxWidth: .infinity, minHeight: FCListRowGeometry.minHeight, alignment: .leading)
        .contentShape(Rectangle())
    }

    public static func subtitle(for entry: ExerciseLibraryEntry) -> String {
        var parts: [String] = []
        if entry.item.kind == .custom {
            parts.append(String(localized: "exercise.kind.custom"))
        } else {
            parts.append(
                entry.equipmentClass.flatMap {
                    $0.isEmpty ? nil : (EquipmentClass(catalogLabel: $0)?.displayName ?? $0)
                } ?? String(localized: "exercise.kind.builtIn"))
            if !entry.secondaryMuscleGroups.isEmpty {
                parts.append(
                    String(
                        format: String(localized: "exercise.library.secondaryFormat"),
                        entry.secondaryMuscleGroups.map { BodyPart(catalogMuscleGroup: $0)?.displayName ?? $0 }.joined(
                            separator: String(localized: "archive.export.list.separator"))
                    ))
            }
        }
        if entry.preference?.isHidden == true {
            parts.append(String(localized: "exercise.library.hiddenTag"))
        }
        return parts.joined(separator: " · ")
    }
}

/// The group row of `DS-LIST-ROW` (§4.7, M2-02): `headline` title → trailing
/// note → expand symbol (`FCSymbol(.collapse)`, rotated up while expanded) →
/// tri-state selection circle. Two separate hit areas, each >= 44: the circle
/// toggles the whole group, the rest of the row expands / collapses.
///
/// The circle state is never set by the caller: `selectionState` is computed
/// from `childSelections`, so a partial state can only come from the
/// children. VoiceOver reads one element ("title, note, selection state,
/// expanded state") with 「切换选择」and 「展开 / 折叠」actions.
public struct FCListGroupRow: View {
    public enum SelectionState: Sendable, Equatable {
        case noneSelected
        case partiallySelected
        case allSelected

        /// No children, or no child selected → `noneSelected`; every child
        /// selected → `allSelected`; otherwise `partiallySelected`.
        public init(childSelections: [Bool]) {
            let selectedCount = childSelections.filter { $0 }.count
            if selectedCount == 0 {
                self = .noneSelected
            } else if selectedCount == childSelections.count {
                self = .allSelected
            } else {
                self = .partiallySelected
            }
        }
    }

    private let title: String
    private let note: String?
    private let childSelections: [Bool]
    private let isExpanded: Bool
    private let onToggleSelection: () -> Void
    private let onToggleExpansion: () -> Void

    public init(
        title: String,
        note: String? = nil,
        childSelections: [Bool],
        isExpanded: Bool,
        onToggleSelection: @escaping () -> Void,
        onToggleExpansion: @escaping () -> Void
    ) {
        self.title = title
        self.note = note
        self.childSelections = childSelections
        self.isExpanded = isExpanded
        self.onToggleSelection = onToggleSelection
        self.onToggleExpansion = onToggleExpansion
    }

    public var selectionState: SelectionState {
        SelectionState(childSelections: childSelections)
    }

    public var body: some View {
        HStack(spacing: 0) {
            Button(action: onToggleExpansion) {
                HStack(spacing: FCPrimitives.space2) {
                    Text(title)
                        .fcFont(.headline)
                        .foregroundStyle(FCSemanticColors.textPrimary)
                        .fixedSize(horizontal: false, vertical: true)
                    Spacer(minLength: FCPrimitives.space2)
                    if let note {
                        Text(note)
                            .fcFont(.caption)
                            .foregroundStyle(FCSemanticColors.textSecondary)
                    }
                    FCSymbol(.collapse)
                        .rotationEffect(.degrees(isExpanded ? 180 : 0))
                }
                .frame(maxWidth: .infinity, minHeight: FCListRowGeometry.minHeight)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            Button(action: onToggleSelection) {
                FCListSelectionCircle(circleState)
                    .frame(minWidth: 44, minHeight: FCListRowGeometry.minHeight, alignment: .trailing)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
        .frame(maxWidth: .infinity, minHeight: FCListRowGeometry.minHeight)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(accessibilityLabelText))
        .accessibilityValue(Text(accessibilityValueText))
        .accessibilityAction(.default, onToggleExpansion)
        .accessibilityAction(named: Text("designSystem.listRow.action.toggleSelection"), onToggleSelection)
        .accessibilityAction(
            named: Text(
                isExpanded
                    ? LocalizedStringKey("designSystem.listRow.action.collapse")
                    : LocalizedStringKey("designSystem.listRow.action.expand")
            ),
            onToggleExpansion
        )
    }

    private var circleState: FCListSelectionCircle.State {
        switch selectionState {
        case .noneSelected: return .unselected
        case .partiallySelected: return .partial
        case .allSelected: return .selected
        }
    }

    private var accessibilityLabelText: String {
        guard let note else { return title }
        return "\(title)，\(note)"
    }

    private var accessibilityValueText: String {
        let selection: String
        switch selectionState {
        case .noneSelected: selection = String(localized: "designSystem.listRow.state.none")
        case .partiallySelected: selection = String(localized: "designSystem.listRow.state.partial")
        case .allSelected: selection = String(localized: "designSystem.listRow.state.all")
        }
        let expansion =
            isExpanded
            ? String(localized: "designSystem.listRow.state.expanded")
            : String(localized: "designSystem.listRow.state.collapsed")
        return "\(selection)，\(expansion)"
    }
}

/// The selection circle of `FCListRow` / `FCListGroupRow`: unselected and
/// selected reuse `FCSetStateCircle` (pending / completed); partial is an
/// `action.primary` fill with a white `−`. Decorative.
struct FCListSelectionCircle: View {
    enum State {
        case unselected
        case partial
        case selected
    }

    private let state: State

    init(_ state: State) {
        self.state = state
    }

    var body: some View {
        switch state {
        case .unselected:
            FCSetStateCircle(.pending)
        case .selected:
            FCSetStateCircle(.completed)
        case .partial:
            ZStack {
                Circle().fill(FCSemanticColors.actionPrimary)
                FCSymbol(.minus, color: FCSemanticColors.actionOn)
            }
            .frame(width: 22, height: 22)
            .accessibilityHidden(true)
        }
    }
}

#if DEBUG
    #Preview("Exercise library rows") {
        let now = Date(timeIntervalSince1970: 0)
        let favoriteID = StableExerciseID(rawValue: "preview.exercise.favorite")!
        let customID = StableExerciseID(rawValue: "preview.exercise.custom")!
        let favorite = try! ExerciseCatalogItem.makeBuiltIn(
            id: favoriteID,
            canonicalName: "Fictional Bench Press",
            recordMode: .weightReps,
            metadataVersion: "preview",
            provenanceRef: "preview.favorite",
            now: now
        )
        let custom = try! ExerciseCatalogItem.makeCustom(
            id: customID,
            canonicalName: "Fictional Custom Exercise",
            recordMode: .reps,
            now: now
        )
        VStack(spacing: 0) {
            FCExerciseLibraryRowLabel(
                entry: ExerciseLibraryEntry(
                    item: favorite,
                    preference: ExercisePreference(exerciseID: favoriteID, isFavorite: true),
                    primaryMuscleGroup: BodyPart.chest.canonicalLabel,
                    equipmentClass: EquipmentClass.barbell.canonicalLabel
                )
            )
            FCListRowDivider()
            FCExerciseLibraryRowLabel(entry: ExerciseLibraryEntry(item: custom, preference: nil))
        }
        .padding(.horizontal, FCPrimitives.space4)
    }

    #Preview("List rows") {
        VStack(spacing: 0) {
            FCListRow(title: String(localized: "designSystem.listRow.sampleProfile"), showsDisclosure: true) {}
            FCListRowDivider()
            FCListRow(
                title: String(localized: "designSystem.listRow.sampleLastSession"),
                subtitle: "Fictional session summary.\nPractice the same movement next time.",
                note: String(localized: "designSystem.listRow.sampleDaysAgo"), action: {})
            FCListRowDivider()
            FCListRow(
                title: "Fictional Bench Press", leading: .equipmentSlot(.barbell),
                note: String(localized: "designSystem.listRow.sampleReps"),
                isSelected: true, toggle: {}
            )
            FCListRowDivider()
            FCListRow(
                title: "Fictional Push-Up", leading: .equipmentSlot(nil), isIndented: true,
                isSelected: false, toggle: {}
            )
            FCListRowDivider()
            FCListRow.unavailable(
                title: String(localized: "archive.export.group.bodyData"),
                reason: String(localized: "archive.viewer.home.notIncluded"))
        }
    }

    #Preview("Group rows") {
        VStack(spacing: 0) {
            FCListGroupRow(
                title: String(localized: "bodyPart.chest"),
                note: String(localized: "designSystem.listRow.sampleThreeExercises"),
                childSelections: [true, false, true], isExpanded: true,
                onToggleSelection: {}, onToggleExpansion: {}
            )
            FCListRow(title: "Fictional Bench Press", isIndented: true, isSelected: true, toggle: {})
            FCListGroupRow(
                title: String(localized: "bodyPart.back"),
                note: String(localized: "designSystem.listRow.sampleTwoExercises"), childSelections: [true, true],
                isExpanded: false,
                onToggleSelection: {}, onToggleExpansion: {}
            )
            FCListGroupRow(
                title: String(localized: "designSystem.listRow.sampleLegs"), childSelections: [false, false],
                isExpanded: false,
                onToggleSelection: {}, onToggleExpansion: {}
            )
        }
    }
#endif

/// The 1pt divider between list rows (§6: "分割线：1pt，`surface.divider`").
/// A separate view rather than baked into `FCListRow` so callers composing
/// rows in a plain `VStack` (not a native `List`, which draws its own
/// separators) control exactly where dividers appear.
public struct FCListRowDivider: View {
    public init() {}

    public var body: some View {
        Rectangle()
            .fill(FCSemanticColors.surfaceDivider)
            .frame(height: 1)
    }
}

/// The section label (§8 "区段标签": `sectionLabel`, `text.secondary`).
public struct FCSectionLabel: View {
    private let title: String

    public init(_ title: String) {
        self.title = title
    }

    public var body: some View {
        Text(title)
            .fcFont(.sectionLabel)
            .foregroundStyle(FCSemanticColors.textSecondary)
    }
}

/// The list group entry row (§8.1 "列表分组入口行": "已归档 · N ›" /
/// "已处理 · N ›", `sectionLabel` `text.secondary` + trailing `›`).
public struct FCGroupEntryRow: View {
    private let title: String
    private let count: Int
    private let action: () -> Void

    public init(title: String, count: Int, action: @escaping () -> Void) {
        self.title = title
        self.count = count
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            HStack(spacing: FCPrimitives.space2) {
                Text(verbatim: "\(title) · \(count)")
                    .fcFont(.sectionLabel)
                    .foregroundStyle(FCSemanticColors.textSecondary)
                Spacer(minLength: FCPrimitives.space2)
                FCSymbol(.forward)
            }
            .frame(maxWidth: .infinity, minHeight: 44)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// The label–value row (§8.1 "标签-值两栏行": label `callout` 400
/// `text.secondary` at x=16, value at x=112 (a 96pt label column), row
/// height 48–52, rows separated by `FCListRowDivider`). Used by the 02
/// redraw, student-detail profile section, and edit-profile page.
///
/// `value` is any view: plain `body` text, a control such as a `Toggle`
/// with `FCToggleStyle`, or text plus a trailing element. Pass `action` to
/// make the whole row tappable with a trailing `›`; pass
/// `showsDisclosure: true` without an action when the row is the label of
/// an enclosing `Menu`. Rows with a view-builder value keep their children
/// separately accessible (controls stay operable); plain-text rows read as
/// one element.
public struct FCLabelValueRow<Value: View>: View {
    private let label: String
    private let value: Value
    private let action: (() -> Void)?
    private let showsDisclosure: Bool
    private let combinesAccessibility: Bool

    /// Width of the label column. The value column therefore starts at x=112
    /// once the page's `space.4` margin is included. `FCStepperField` aligns
    /// its caption to the same inset.
    static var labelColumnWidth: CGFloat { 112 - FCPrimitives.space4 }

    public init(
        label: String,
        showsDisclosure: Bool? = nil,
        action: (() -> Void)? = nil,
        @ViewBuilder value: () -> Value
    ) {
        self.init(
            label: label, showsDisclosure: showsDisclosure, action: action, combinesAccessibility: false, value: value()
        )
    }

    fileprivate init(
        label: String,
        showsDisclosure: Bool?,
        action: (() -> Void)?,
        combinesAccessibility: Bool,
        value: Value
    ) {
        self.label = label
        self.action = action
        self.showsDisclosure = showsDisclosure ?? (action != nil)
        self.combinesAccessibility = combinesAccessibility
        self.value = value
    }

    public var body: some View {
        if let action {
            Button(action: action) { content }
                .buttonStyle(.plain)
        } else if combinesAccessibility {
            content
                .accessibilityElement(children: .combine)
        } else {
            content
        }
    }

    private var content: some View {
        HStack(spacing: 0) {
            Text(label)
                .fcFont(.callout, weight: .regular)
                .foregroundStyle(FCSemanticColors.textSecondary)
                .frame(width: Self.labelColumnWidth, alignment: .leading)
            value
                .frame(maxWidth: .infinity, alignment: .leading)
            if showsDisclosure {
                FCSymbol(.forward)
            }
        }
        .frame(maxWidth: .infinity, minHeight: 52)
        .contentShape(Rectangle())
    }
}

extension FCLabelValueRow where Value == FCLabelValueText {
    /// A row whose value is plain `body` `text.primary` text.
    public init(label: String, value: String, showsDisclosure: Bool? = nil, action: (() -> Void)? = nil) {
        self.init(
            label: label,
            showsDisclosure: showsDisclosure,
            action: action,
            combinesAccessibility: true,
            value: FCLabelValueText(value)
        )
    }
}

/// The plain-text value of an `FCLabelValueRow` (`body`, `text.primary`).
public struct FCLabelValueText: View {
    private let text: String

    public init(_ text: String) {
        self.text = text
    }

    public var body: some View {
        Text(text)
            .fcFont(.body)
            .foregroundStyle(FCSemanticColors.textPrimary)
    }
}

private struct FCCompactRowsKey: EnvironmentKey {
    static let defaultValue = false
}

extension EnvironmentValues {
    /// Compact list density (archive viewer 「列表密度 · 紧凑」): `FCListRow` uses its 44pt minimum
    /// height instead of 52. Off everywhere else.
    var fcCompactRows: Bool {
        get { self[FCCompactRowsKey.self] }
        set { self[FCCompactRowsKey.self] = newValue }
    }
}

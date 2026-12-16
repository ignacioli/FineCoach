import SwiftUI

/// The filter chip (§8 "筛选胶囊（07）": height 30 capsule; unselected
/// `surface.selected` bg + `chipLabel` `text.primary`; selected
/// `action.primary` bg + white text).
public struct FCFilterChip: View {
    private let title: String
    private let isSelected: Bool
    private let action: () -> Void

    public init(title: String, isSelected: Bool, action: @escaping () -> Void) {
        self.title = title
        self.isSelected = isSelected
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            ViewThatFits(in: .horizontal) {
                Text(title)
                    .fcFont(.chipLabel)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                    .fixedSize(horizontal: true, vertical: false)
                Text(title)
                    .fcFont(.chipLabel)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .foregroundStyle(isSelected ? FCSemanticColors.actionOn : FCSemanticColors.textPrimary)
            .padding(.horizontal, FCPrimitives.space3)
            .frame(minHeight: 30)
            .background(
                Capsule().fill(isSelected ? FCSemanticColors.actionPrimary : FCSemanticColors.surfaceSelected)
            )
        }
        .buttonStyle(.plain)
        .frame(minHeight: 44)
        .contentShape(Rectangle())
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

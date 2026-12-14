import SwiftUI

struct SaveStatusView: View {
    let status: PersistenceProjectionStatus
    let onRetry: () -> Void

    var body: some View {
        if let presentation {
            VStack(alignment: .leading, spacing: FCPrimitives.space2) {
                FCSaveStatusView(status: presentation.status)
                    .accessibilityIdentifier(presentation.identifier)

                if presentation.showsRetry {
                    Text(String(localized: "session.save.finishBlocked"))
                        .fcFont(.caption)
                        .foregroundStyle(FCSemanticColors.statusDestructive)
                        .accessibilityIdentifier(FCAccessibilityID.activeSessionFinishBlocked)

                    FCButton(title: String(localized: "session.save.retry"), action: onRetry)
                        .accessibilityIdentifier(FCAccessibilityID.activeSessionRetry)
                }
            }
        }
    }

    /// `.saved` renders nothing. The page also omits this view in that state.
    private var presentation: SaveStatusPresentation? {
        switch status {
        case .saving:
            return SaveStatusPresentation(
                status: .saving,
                identifier: FCAccessibilityID.activeSessionSaveStatusSaving,
                showsRetry: false
            )
        case .failed:
            return SaveStatusPresentation(
                status: .failed,
                identifier: FCAccessibilityID.activeSessionSaveStatusFailed,
                showsRetry: true
            )
        case .saved:
            return nil
        }
    }

    private struct SaveStatusPresentation {
        let status: FCSaveStatusView.Status
        let identifier: String
        let showsRetry: Bool
    }
}

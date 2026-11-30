import SwiftUI

extension Binding where Value == String {
    /// Adapts locale-dependent decimal keyboards at the input boundary only.
    /// Keep incomplete text editable; multiple separators remain invalid for
    /// the existing strict parser. A comma never means a grouping separator.
    func decimalInput() -> Binding<String> {
        Binding(
            get: { wrappedValue },
            set: { wrappedValue = $0.replacingOccurrences(of: ",", with: ".") }
        )
    }
}

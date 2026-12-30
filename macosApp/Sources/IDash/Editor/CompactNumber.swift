import SwiftUI

/// Two grid cells: a short label and a whole-number layer property.
struct CompactNumber: View {
    @Environment(EditorModel.self) private var model
    let id: String
    let label: String
    let field: String
    var minimum = -100_000.0
    var fallback = 0.0

    var body: some View {
        let value = Binding { model[id, number: field, fallback: fallback].rounded() } set: {
            model[id, number: field, fallback: fallback] = min(100_000, max(minimum, $0))
        }
        Text(label).foregroundStyle(.secondary).lineLimit(1).fixedSize().accessibilityHidden(true)
        TextField(label, value: value, format: .number.grouping(.never).precision(.fractionLength(0)))
            .labelsHidden()
            .textFieldStyle(.roundedBorder)
            .multilineTextAlignment(.trailing)
            .monospacedDigit()
            .frame(minWidth: 44)
            .help(label)
    }
}

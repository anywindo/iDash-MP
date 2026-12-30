import SwiftUI

/// A text field with its label above, which suits narrow side panels.
struct StackedField: View {
    let label: String
    @Binding var text: String
    var prompt: String?
    var multiline = false

    var body: some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(label).font(.callout).foregroundStyle(.secondary).accessibilityHidden(true)
            TextField(label, text: $text, prompt: Text(prompt ?? label), axis: multiline ? .vertical : .horizontal)
                .labelsHidden()
                .textFieldStyle(.roundedBorder)
                .multilineTextAlignment(.leading)
                .lineLimit(multiline ? 2...6 : 1...1)
                .autocorrectionDisabled()
        }
    }
}

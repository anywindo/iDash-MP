import SwiftUI

/// Integer entry that allows an empty value, unlike a formatted number field.
struct DigitsField: View {
    let label: String
    @Binding var text: String
    var hint: String?
    var unit: String?
    var prompt: String?

    var body: some View {
        LabeledContent {
            HStack(spacing: 6) {
                Spacer(minLength: 0)
                if unit == "Rp" { Text(verbatim: "Rp").foregroundStyle(.secondary) }
                TextField(label, text: $text, prompt: prompt.map { Text($0) } ?? Text(verbatim: "–"))
                    .labelsHidden()
                    .multilineTextAlignment(unit == "Rp" ? .leading : .trailing)
                    .fixedSize(horizontal: unit == "Rp" && (prompt == nil || !text.isEmpty), vertical: false)
                    .onChange(of: text) { if text != text.digits { text = text.digits } }
                if let unit, unit != "Rp" { Text(unit).foregroundStyle(.secondary) }
            }
        } label: {
            Labeled(label, hint)
        }
    }
}

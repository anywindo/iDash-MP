import SwiftUI

struct TextRow: View {
    let label: String
    @Binding var text: String
    var hint: String?
    var prompt = ""
    var limit = 10_000
    var multiline = false

    var body: some View {
        TextField(text: $text, prompt: Text(prompt), axis: multiline ? .vertical : .horizontal) { Labeled(label, hint) }
            .lineLimit(multiline ? 3...8 : 1...1)
            .autocorrectionDisabled()
            .onChange(of: text) { if text.count > limit { text = text.limit(limit) } }
    }
}

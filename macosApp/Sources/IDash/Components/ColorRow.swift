import SwiftUI

struct ColorRow: View {
    let label: String
    @Binding var hex: String
    var empty: String?
    @State private var draft = ""

    init(_ label: String, _ hex: Binding<String>, empty: String? = nil) {
        self.label = label; _hex = hex; self.empty = empty
    }

    private var color: Binding<Color> {
        Binding { RGBA.parse(hex, fallback: .white).color } set: { next in
            let c = next.resolve(in: EnvironmentValues())
            hex = RGBA(r: Double(c.red), g: Double(c.green), b: Double(c.blue)).hex
        }
    }

    var body: some View {
        LabeledContent {
            HStack(spacing: 6) {
                if empty != nil && !hex.isEmpty {
                    Button(empty ?? "", systemImage: "xmark.circle.fill") { hex = "" }
                        .labelStyle(.iconOnly).buttonStyle(.borderless).foregroundStyle(.secondary)
                }
                TextField(label, text: $draft, prompt: Text(empty ?? "#000000"))
                    .labelsHidden()
                    .monospaced()
                    .multilineTextAlignment(.trailing)
                    .textFieldStyle(.roundedBorder).controlSize(.small)
                    .frame(minWidth: 76, maxWidth: 110)
                    .onSubmit(commit)
                ColorPicker(label, selection: color, supportsOpacity: false).labelsHidden()
            }
        } label: { Text(label).fixedSize() }
        .onChange(of: hex, initial: true) { draft = hex }
        .onChange(of: draft) { if draft.wholeMatch(of: /#[0-9a-fA-F]{6}/) != nil { commit() } }
    }

    private func commit() {
        let next = draft.trimmed
        guard next.caseInsensitiveCompare(hex) != .orderedSame else { return }
        if next.wholeMatch(of: /#[0-9a-fA-F]{6}/) != nil || (next.isEmpty && empty != nil) { hex = next } else { draft = hex }
    }
}

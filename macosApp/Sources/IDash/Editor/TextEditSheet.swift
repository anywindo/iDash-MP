import SwiftUI

struct TextEditSheet: View {
    @Environment(EditorModel.self) private var model
    let layer: Layer
    @State private var text: String

    init(layer: Layer) {
        self.layer = layer
        _text = State(initialValue: layer.str("text"))
    }

    var body: some View {
        FormSheet(title: tr("editor.inspector.text"), confirm: tr("common.save"), height: 300) {
            model.edit(layer.id, "text", .string(text))
            model.editingText = nil
        } content: {
            TextEditor(text: $text)
                .font(.body)
                .scrollContentBackground(.hidden)
                .frame(height: 120)
                .accessibilityLabel(tr("editor.inspector.text"))
        }
    }
}

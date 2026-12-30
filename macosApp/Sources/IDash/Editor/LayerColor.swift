import SwiftUI

struct LayerColor: View {
    @Environment(EditorModel.self) private var model
    let id: String, key: String, field: String, fallback: String
    let empty: String?

    init(_ id: String, _ key: String, _ field: String, _ fallback: String = "", empty: String? = nil) {
        self.id = id; self.key = key; self.field = field; self.fallback = fallback; self.empty = empty
    }

    var body: some View {
        @Bindable var model = model
        ColorRow(tr("editor.inspector.\(key)"), $model[id, text: field, fallback: fallback], empty: empty.map { tr("editor.inspector.\($0)") })
    }
}

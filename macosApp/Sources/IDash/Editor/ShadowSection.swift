import SwiftUI

struct ShadowSection: View {
    @Environment(EditorModel.self) private var model
    let id: String

    var body: some View {
        @Bindable var model = model
        Section {
            Toggle(tr("editor.inspector.dropShadow"), isOn: $model[id, flag: "shadowEnabled"])
            if model[id, flag: "shadowEnabled"] {
                LayerNumber(id, "blur", "shadowBlur", 0...80, 12)
                LayerColor(id, "color", "shadowColor", "rgba(0,0,0,0.35)")
                LayerNumber(id, "offsetX", "shadowOffsetX")
                LayerNumber(id, "offsetY", "shadowOffsetY", -100_000...100_000, 6)
            }
        }
    }
}

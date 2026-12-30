import SwiftUI

struct TransformSection: View {
    @Environment(EditorModel.self) private var model
    let id: String
    let layer: Layer

    var body: some View {
        @Bindable var model = model
        PanelSection(title: tr("editor.inspector.title"), note: layer.kindLabel) {
            StackedField(label: tr("editor.inspector.name"), text: $model[id, text: "name", fallback: ""])
            Grid(alignment: .leading, horizontalSpacing: 6, verticalSpacing: 8) {
                GridRow {
                    CompactNumber(id: id, label: "X", field: "x")
                    CompactNumber(id: id, label: "Y", field: "y")
                }
                GridRow {
                    CompactNumber(id: id, label: tr("editor.inspector.width"), field: "width", minimum: 1, fallback: 100)
                    CompactNumber(id: id, label: tr("editor.inspector.height"), field: "height", minimum: 1, fallback: 100)
                }
            }
            NudgeRow()
        }
        Section {
            LayerNumber(id, "rotation", "rotation", -360...360)
            HStack(spacing: 10) {
                IconButton(tr("editor.inspector.rotateLeft"), "rotate.left") { model.perform("turn", ["by": -90]) }
                IconButton(tr("editor.inspector.rotateRight"), "rotate.right") { model.perform("turn", ["by": 90]) }
                Button { model.edit(id, "rotation", 0) } label: { Text(verbatim: "0°") }
                    .disabled(layer.rotation.rounded() == 0)
                Spacer()
                IconButton(tr("editor.inspector.flipHorizontal"), "arrow.left.and.right.righttriangle.left.righttriangle.right") { LayerAction.flipH.run(model) }
                IconButton(tr("editor.inspector.flipV"), "arrow.up.and.down.righttriangle.up.righttriangle.down") { LayerAction.flipV.run(model) }
            }
            .buttonStyle(.borderless)
            NumberRow(tr("editor.inspector.opacity"), $model[opacity: id], 0...100)
            OptionPicker(tr("editor.inspector.blendMode"), $model[id, text: "blendMode", fallback: "source-over"],
                         model.app.config.blendModes.map { Option(id: $0, label: tr("editor.blend.\($0)")) })
        }
    }
}

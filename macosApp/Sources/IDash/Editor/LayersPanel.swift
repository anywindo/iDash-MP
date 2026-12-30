import SwiftUI

struct LayersPanel: View {
    @Environment(EditorModel.self) private var model

    var body: some View {
        @Bindable var model = model
        let layers = Array(model.doc.layers.reversed())
        List(layers, selection: $model.selection) { LayerRow(layer: $0) }
            .listStyle(.sidebar)
            .contextMenu(forSelectionType: String.self) { ids in
                if ids.isEmpty {
                    Button(tr("editor.context.paste")) { model.perform("paste") }.disabled(!model.doc.canPaste)
                } else if ids == model.selection {
                    LayerActionMenu()
                } else if let id = ids.first {
                    Button(tr(model.layer(id)?.locked == true ? "editor.layers.unlock" : "editor.layers.lock")) {
                        model.edit(id, "locked", .bool(model.layer(id)?.locked != true))
                    }
                    Button(tr("editor.context.bringForward")) { model.perform("move", ["delta": 1, "id": .string(id)]) }
                    Button(tr("editor.context.sendBackward")) { model.perform("move", ["delta": -1, "id": .string(id)]) }
                    Divider()
                    Button(tr("editor.layers.delete"), role: .destructive) { model.perform("delete", ["id": .string(id)]) }
                }
            } primaryAction: { ids in
                if ids.count == 1, let id = ids.first, let layer = model.layer(id), layer.type == "text" { model.editingText = layer }
            }
            .onDeleteCommand { model.perform("delete", ["unlocked": true]) }
            .overlay { if layers.isEmpty { Hint(tr("editor.layers.empty")).padding() } }
            .safeAreaBar(edge: .bottom) {
                HStack(spacing: 10) {
                    Text(tr("editor.layers.title", ["count": layers.count])).font(.callout).foregroundStyle(.secondary)
                    Spacer()
                    IconButton(tr("editor.context.bringForward"), "chevron.up") { model.perform("move", ["delta": 1]) }
                        .disabled(model.single == nil)
                    IconButton(tr("editor.context.sendBackward"), "chevron.down") { model.perform("move", ["delta": -1]) }
                        .disabled(model.single == nil)
                    IconButton(tr("editor.layers.delete"), "trash") { model.perform("delete") }
                        .disabled(model.doc.selection.isEmpty)
                    IconButton(tr("editor.layers.addSlot"), "plus") { model.add("slot") }
                }
                .buttonStyle(.borderless)
                .padding(12)
            }
    }
}

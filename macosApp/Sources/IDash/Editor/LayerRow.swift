import SwiftUI

struct LayerRow: View {
    @Environment(EditorModel.self) private var model
    let layer: Layer
    @State private var hovering = false

    var body: some View {
        HStack(spacing: 8) {
            Label {
                VStack(alignment: .leading, spacing: 1) {
                    Text(layer.name).lineLimit(1)
                    Text(layer.kindLabel + (layer.type == "group" ? " (\(layer.children.count))" : ""))
                        .font(.caption).foregroundStyle(.secondary).lineLimit(1)
                }
            } icon: {
                Image(systemName: layer.symbol)
            }
            Spacer(minLength: 4)
            IconButton(tr(layer.locked ? "editor.layers.unlock" : "editor.layers.lock"), layer.locked ? "lock.fill" : "lock.open") {
                model.edit(layer.id, "locked", .bool(!layer.locked))
            }
            .opacity(layer.locked || hovering ? 1 : 0)
            IconButton(tr(layer.visible ? "editor.layers.hide" : "editor.layers.show"), layer.visible ? "eye" : "eye.slash") {
                model.edit(layer.id, "visible", .bool(!layer.visible))
            }
            .opacity(!layer.visible || hovering ? 1 : 0)
        }
        .buttonStyle(.borderless)
        .onHover { hovering = $0 }
    }
}

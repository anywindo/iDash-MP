import SwiftUI

struct InspectorPanel: View {
    @Environment(EditorModel.self) private var model

    var body: some View {
        if let layer = model.single {
            Form {
                TransformSection(id: layer.id, layer: layer)
                switch layer.type {
                case "group":
                    Section {
                        Button(tr("editor.inspector.ungroup", ["count": layer.children.count])) { model.perform("ungroup") }
                    }
                case "slot":
                    Section {
                        LayerNumber(layer.id, "radius", "radius", 0...160)
                        FitPicker(id: layer.id, fallback: "cover")
                    }
                case "rect", "ellipse", "star", "polygon": ShapeSection(id: layer.id, type: layer.type)
                case "line", "arrow":
                    Section {
                        LayerColor(layer.id, "stroke", "stroke", "#111827")
                        LayerNumber(layer.id, "thickness", "strokeWidth", 1...60, 6)
                    }
                case "text": TextSections(id: layer.id)
                case "image":
                    Section {
                        Button(tr("editor.inspector.replaceImage")) { model.pickImage(replacing: layer.id) }
                        FitPicker(id: layer.id, fallback: "contain")
                        LayerNumber(layer.id, "radius", "radius", 0...160)
                    }
                default: EmptyView()
                }
                if layer.type != "slot" && layer.type != "group" { ShadowSection(id: layer.id) }
                Section(tr("editor.inspector.alignToCanvas")) {
                    HStack(spacing: 12) {
                        IconButton(tr("editor.inspector.canvasAlignLeft"), "align.horizontal.left") { align("left") }
                        IconButton(tr("editor.inspector.canvasAlignCenterH"), "align.horizontal.center") { align("centerH") }
                        IconButton(tr("editor.inspector.canvasAlignCenterV"), "align.vertical.center") { align("centerV") }
                        IconButton(tr("editor.inspector.canvasAlignRight"), "align.horizontal.right") { align("right") }
                    }
                    .frame(maxWidth: .infinity)
                    .buttonStyle(.borderless)
                }
                Section {
                    FlowLayout {
                        Button(tr("editor.inspector.duplicate")) { model.perform("duplicate") }
                        Button(tr("editor.inspector.bringForward")) { LayerAction.bringForward.run(model) }
                        Button(tr("editor.inspector.sendBackward")) { LayerAction.sendBackward.run(model) }
                        Button(tr("editor.inspector.delete"), role: .destructive) { model.perform("delete", ["id": .string(layer.id)]) }
                    }
                }
            }
            .formStyle(.grouped)
            .id(layer.id)
        } else if model.doc.selection.isEmpty {
            ContentUnavailableView(tr("editor.inspector.noLayerSelected"), systemImage: "square.dashed", description: Text(tr("editor.inspector.emptySelect")))
        } else {
            MultiSelectionPanel()
        }
    }

    private func align(_ mode: String) { model.perform("alignCanvas", ["mode": .string(mode)]) }
}

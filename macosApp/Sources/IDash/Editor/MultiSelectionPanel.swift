import SwiftUI

struct MultiSelectionPanel: View {
    @Environment(EditorModel.self) private var model

    private let modes: [(String, String, String)] = [
        ("left", "alignLeft", "align.horizontal.left"), ("centerH", "alignCenterH", "align.horizontal.center"),
        ("right", "alignRight", "align.horizontal.right"), ("top", "alignTop", "align.vertical.top"),
        ("centerV", "alignCenterV", "align.vertical.center"), ("bottom", "alignBottom", "align.vertical.bottom"),
    ]

    var body: some View {
        let count: [String: any CustomStringConvertible] = ["count": model.doc.selection.count]
        Form {
            PanelSection(title: tr("editor.inspector.selectedLayers", count), note: tr("editor.inspector.multiHint")) {
                HStack(spacing: 0) {
                    ForEach(modes, id: \.0) { mode, key, symbol in
                        IconButton(tr("editor.inspector.\(key)"), symbol) { model.perform("align", ["mode": .string(mode)]) }
                            .frame(maxWidth: .infinity)
                    }
                }
                .buttonStyle(.borderless)
                NudgeRow()
            }
            Section {
                FlowLayout {
                    Button(tr("editor.context.group")) { model.perform("group") }
                    Button(tr("editor.inspector.duplicate")) { model.perform("duplicate") }
                    Button(tr("editor.inspector.flipH")) { LayerAction.flipH.run(model) }
                    Button(tr("editor.inspector.flipV")) { LayerAction.flipV.run(model) }
                }
                Button(tr("editor.inspector.deleteSelection", count), role: .destructive) { model.perform("delete") }
            }
        }
        .formStyle(.grouped)
    }
}

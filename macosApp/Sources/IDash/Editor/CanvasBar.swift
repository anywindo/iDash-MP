import SwiftUI

struct CanvasBar: View {
    @Environment(EditorModel.self) private var model

    var body: some View {
        @Bindable var model = model
        HStack(spacing: 10) {
            Menu(tr("mobile.view"), systemImage: "eye") {
                Toggle(tr("editor.canvas.preview"), isOn: $model.preview)
                Toggle(tr("editor.canvas.snap"), isOn: $model.snap)
                Toggle(tr("editor.canvas.rulers"), isOn: $model.rulers)
                Picker(tr("editor.canvas.rulers"), selection: $model.rulerUnit) {
                    ForEach(["px", "mm", "in"], id: \.self) { Text($0).tag($0) }
                }
                .pickerStyle(.inline)
                .disabled(!model.rulers)
                Divider()
                Button(tr("mobile.addGuideH")) { model.setGuides(model.doc.guides + [Guide(vertical: false, pos: Double(model.doc.height / 2))]) }
                Button(tr("mobile.addGuideV")) { model.setGuides(model.doc.guides + [Guide(vertical: true, pos: Double(model.doc.width / 2))]) }
                if !model.doc.guides.isEmpty {
                    Button("\(tr("editor.canvas.clearGuides")) (\(model.doc.guides.count))") { model.setGuides([]) }
                }
            }
            .fixedSize()
            if !model.doc.selection.isEmpty {
                Divider().frame(height: 14)
                Text(model.single?.name ?? tr("editor.inspector.selectedCount", ["count": model.doc.selection.count]))
                    .foregroundStyle(.secondary).lineLimit(1).layoutPriority(-1)
                IconButton(tr("editor.context.duplicate"), "plus.square.on.square") { model.perform("duplicate") }
                IconButton(tr("editor.context.delete"), "trash") { model.perform("delete") }
                Menu(tr("editor.toolbar.edit"), systemImage: "ellipsis.circle") { LayerActionMenu() }
                    .labelStyle(.iconOnly).menuIndicator(.hidden).fixedSize().help(tr("editor.toolbar.edit"))
            }
            Spacer(minLength: 0)
            IconButton(tr("editor.canvas.zoomOut"), "minus.magnifyingglass", action: model.zoomOut)
            Button(action: model.fit) {
                Text(model.zoom, format: .percent.precision(.fractionLength(0))).monospacedDigit().frame(minWidth: 40)
            }
            .help(tr("editor.canvas.fitTitle"))
            IconButton(tr("editor.canvas.zoomIn"), "plus.magnifyingglass", action: model.zoomIn)
        }
        .buttonStyle(.borderless)
        .menuStyle(.button)
        .padding(.horizontal, 12)
        .frame(height: 34)
    }
}

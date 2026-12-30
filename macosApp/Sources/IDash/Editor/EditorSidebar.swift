import SwiftUI

struct EditorSidebar: View {
    @Environment(EditorModel.self) private var model

    var body: some View {
        @Bindable var model = model
        VStack(spacing: 0) {
            Picker(tr("editor.settings.tabTemplate"), selection: $model.sidePanel) {
                Text(tr("editor.settings.tabLayers")).tag("layers")
                Text(tr("editor.settings.tabTemplate")).tag("template")
                Text(tr("editor.inspector.layoutTitle")).tag("layout")
            }
            .pickerStyle(.segmented)
            .labelsHidden()
            .controlSize(.small)
            .padding(10)
            switch model.sidePanel {
            case "template": TemplateSettingsPanel()
            case "layout": LayoutPanel(radius: model.doc.layers.first { $0.type == "slot" && $0.num("radius") > 0 }?.num("radius"))
            default: LayersPanel()
            }
        }
    }
}

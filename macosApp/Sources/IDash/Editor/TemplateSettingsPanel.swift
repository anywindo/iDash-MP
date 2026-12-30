import SwiftUI

struct TemplateSettingsPanel: View {
    @Environment(EditorModel.self) private var model

    var body: some View {
        @Bindable var model = model
        let doc = model.doc
        let presets = model.app.config.presets
        Form {
            PanelSection(title: tr("editor.settings.infoTitle"), note: tr("editor.settings.infoNote")) {
                StackedField(label: tr("editor.settings.name"), text: $model[field: "name", \.name])
                StackedField(label: tr("editor.settings.description"), text: $model[field: "description", \.description], multiline: true)
                StackedField(label: tr("editor.settings.tags"), text: $model.tags, prompt: tr("editor.settings.tagsPlaceholder"))
                ThemePickers(theme: $model[field: "theme", \.theme], style: $model[field: "colorStyle", \.colorStyle])
            }
            if model.isLocal {
                PanelSection(title: tr("editor.settings.syncTitle"), note: tr("editor.settings.syncNote")) {
                    Toggle(tr("editor.settings.activeOnKiosk"), isOn: $model.active)
                    OptionPicker(tr("editor.settings.distributionMode"), $model[field: "syncMode", \.syncMode], [
                        "all": tr("editor.settings.syncAll"), "selected": tr("editor.settings.syncSelected"), "none": tr("editor.settings.syncNone"),
                    ])
                    if doc.syncMode == "selected" {
                        DeviceChecklist(devices: doc.devices, selected: $model.targets, empty: tr("editor.settings.noDevices"))
                    }
                }
            }
            PanelSection(title: tr("editor.settings.frameTitle"), note: tr("editor.settings.frameNote")) {
                if !doc.frame.isEmpty {
                    SourceImage(src: model.resolve(doc.frame), label: tr("editor.settings.frameAlt")).frame(height: 120)
                    LabeledContent(tr("editor.canvas.frameOpacity")) {
                        Slider(value: $model.frameOpacity, in: 0.15...1)
                    }
                }
                FlowLayout {
                    Button(tr("editor.settings.uploadFrame"), action: model.pickFrame)
                    if !doc.frame.isEmpty {
                        Button(tr("editor.settings.autoMatch"), action: model.matchSlots)
                        Button(tr("editor.settings.removeFrame"), role: .destructive) { model.set("frame", "") }
                    }
                }
            }
            PanelSection(title: tr("editor.settings.canvasTitle"), note: tr("editor.settings.canvasNote")) {
                OptionPicker(tr("editor.settings.preset"), $model.preset, presets.map { Option(id: $0.id, label: tr($0.label)) })
                ColorRow(tr("editor.settings.background"), $model[field: "background", \.background])
                LabeledContent(tr("editor.settings.pixels")) { Text(verbatim: "\(doc.width) × \(doc.height) px") }
                LabeledContent(tr("editor.settings.print"), value: (presets.first { $0.id == doc.presetId } ?? presets.first)?.mm ?? "")
            }
        }
        .formStyle(.grouped)
    }
}

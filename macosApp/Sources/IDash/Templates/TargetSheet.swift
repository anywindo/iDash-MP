import SwiftUI

struct TargetSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let template: TemplateSummary
    let devices: [Option]
    @State private var active: Bool
    @State private var mode: String
    @State private var ids: [String]

    init(template: TemplateSummary, devices: [Option]) {
        self.template = template
        self.devices = devices
        _active = State(initialValue: template.active)
        _mode = State(initialValue: template.syncMode)
        _ids = State(initialValue: template.targets)
    }

    var body: some View {
        FormSheet(title: tr("templates.targetDialogTitle"), confirm: tr("templates.saveTarget"), height: 480, action: save) {
            Hint("\(tr("templates.targetDescBefore")) \(template.name) \(tr("templates.targetDescAfter"))")
            Section {
                Toggle(tr("templates.activeInCatalog"), isOn: $active)
                OptionPicker(tr("templates.distributionMode"), $mode, ["all": tr("templates.modeAll"), "selected": tr("templates.modeSelected"), "none": tr("templates.modeNone")])
            }
            if mode == "selected" {
                Section { DeviceChecklist(devices: devices, selected: $ids, empty: tr("templates.noDevicesRegistered")) }
            }
        }
    }

    private func save() {
        app.mutate("PATCH", "/api/tenant/templates/\(template.id)", ["is_active": .bool(active), "sync_mode": .string(mode), "target_device_ids": JSONValue(ids)],
                   tr("templates.targetUpdated")) { dismiss() }
    }
}

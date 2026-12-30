import SwiftUI

struct ExportSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let device: Device
    @State private var settings: JSONObject

    init(device: Device) {
        self.device = device
        _settings = State(initialValue: device.hardware.obj("exportSettings"))
    }

    var body: some View {
        FormSheet(title: tr("devices.exportTitle"), confirm: tr("devices.applyToKiosk"), height: 520, action: apply) {
            Text("\(tr("devices.exportDescBefore")) \(device.name)\(tr("devices.exportDescAfter"))")
            Section {
                OptionPicker(tr("devices.format"), $settings[text: "format"], ["png": "PNG", "jpeg": "JPEG"], segmented: true)
                Picker(tr("devices.qualityPpi"), selection: $settings[integer: "ppi"]) {
                    ForEach(Array(Set([150, 300, 600, settings.int("ppi")])).sorted(), id: \.self) { Text("\($0) PPI").tag($0) }
                }
                OptionPicker(tr("devices.colorMode"), $settings[text: "colorMode"], ["rgb": tr("devices.rgbDigital"), "cmyk": tr("devices.cmykPrint")])
            }
            Section {
                Toggle(isOn: $settings[flag: "includeBleed"]) { Labeled(tr("devices.includeBleed"), tr("devices.includeBleedDesc")) }
                if settings.bool("includeBleed") {
                    NumberRow(tr("devices.bleedMm"), $settings[number: "bleed"], 0...25, decimals: 1)
                    ColorRow(tr("devices.bleedColor"), $settings[text: "bleedColor"])
                }
            }
            Button(tr("devices.resetDefault")) { settings = app.config.defaultExport }
        }
    }

    private func apply() {
        app.command(device, "update_hardware_settings", ["exportSettings": .object(settings)]) { dismiss() }
    }
}

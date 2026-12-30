import SwiftUI

struct PrinterSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let device: Device
    @State private var enabled: Bool
    @State private var name: String
    @State private var draft: JSONObject

    init(device: Device) {
        self.device = device
        let settings = device.hardware.obj("printerSettings")
        _enabled = State(initialValue: settings.bool("enabled"))
        _name = State(initialValue: settings.str("deviceName").orNil ?? device.printerName)
        _draft = State(initialValue: settings.obj("optionsByPrinter"))
    }

    private var printers: [JSONObject] { device.hardware.objs("printers") }
    private var options: [Option] {
        var list = [Option(id: "", label: tr("devices.choosePrinterPlaceholder"))]
        list += printers.map { Option(id: $0.str("name"), label: $0.bool("isDefault") ? "\($0.str("name")) \(tr("devices.printerDefault"))" : $0.str("name")) }
        if !list.contains(where: { $0.id == name }) { list.insert(Option(id: name, label: "\(name) \(tr("devices.notDetected"))"), at: 1) }
        return list
    }

    var body: some View {
        FormSheet(title: tr("devices.printerTitle"), confirm: tr("devices.applyToKiosk"), height: 560, action: apply) {
            Text("\(tr("devices.printerDescBefore")) \(device.name).")
            Section {
                Toggle(isOn: $enabled) { Labeled(tr("devices.autoPrint"), tr("devices.autoPrintDesc")) }
                OptionPicker(tr("devices.choosePrinter"), $name, options)
                if printers.isEmpty { Hint(tr("devices.printersUnavailable")) }
            }
            if !name.isEmpty {
                let driver = device.hardware.obj("printerOptionsByName").objs(name)
                Section {
                    if driver.isEmpty { Hint(tr("devices.noDriverOptions")) }
                    ForEach(driver, id: \.self) { option in
                        let key = option.str("key")
                        OptionPicker(option.str("label", key), $draft[driver: name, key: key], choices(option))
                    }
                    HStack {
                        Button(tr("devices.cmdTestPrint"), systemImage: "printer") { app.command(device, "test_print") }.disabled(app.busy)
                        Spacer()
                        if !draft.obj(name).isEmpty { Button(tr("devices.resetDefault")) { draft[name] = nil } }
                    }
                } header: {
                    Text(tr("devices.driverOptions"))
                }
            }
        }
    }

    private func choices(_ option: JSONObject) -> [Option] {
        let list = option.objs("choices").map { Option(id: $0.str("value"), label: $0.str("label")) }
        let fallback = option.str("defaultValue")
        let label = list.first { $0.id == fallback }?.label ?? fallback
        return [Option(id: "", label: label.isEmpty ? tr("devices.printerDefaultOption") : tr("devices.defaultWithLabel", ["label": label]))] + list
    }

    private func apply() {
        app.command(device, "update_hardware_settings", ["printerSettings": ["enabled": .bool(enabled), "deviceName": .string(name), "optionsByPrinter": .object(draft)]]) { dismiss() }
    }
}

nonisolated private extension Dictionary where Key == String, Value == JSONValue {
    subscript(driver name: String, key key: String) -> String {
        get { obj(name).str(key) }
        set {
            var current = obj(name)
            current[key] = newValue.isEmpty ? nil : .string(newValue)
            self[name] = .object(current)
        }
    }
}

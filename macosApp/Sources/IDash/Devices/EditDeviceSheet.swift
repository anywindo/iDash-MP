import SwiftUI

struct EditDeviceSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let device: Device
    @State private var name: String
    @State private var capacity: String
    @State private var message: String
    @State private var price: String
    @State private var reprint: String
    @State private var hours: Bool
    @State private var open: Date
    @State private var close: Date

    init(device d: Device) {
        device = d
        _name = State(initialValue: d.name)
        _capacity = State(initialValue: "\(d.paperCapacity)")
        _message = State(initialValue: d.maintenanceMessage)
        _price = State(initialValue: d.price.map(String.init) ?? "")
        _reprint = State(initialValue: d.reprintPrice.map(String.init) ?? "")
        _hours = State(initialValue: d.hours)
        _open = State(initialValue: .wibTime(d.open))
        _close = State(initialValue: .wibTime(d.close))
    }

    var body: some View {
        FormSheet(title: tr("devices.editTitle"), confirm: tr("common.save"), enabled: !name.isBlank && Int(capacity) != nil, height: 600, action: save) {
            Section {
                TextRow(label: tr("devices.deviceName"), text: $name, limit: 80)
                DigitsField(label: tr("devices.paperCapacity"), text: $capacity)
                TextRow(label: tr("devices.maintMessage"), text: $message, limit: 240)
            }
            Section {
                DigitsField(label: tr("devices.sessionPriceOverride"), text: $price, unit: "Rp", prompt: tr("devices.followTenantPrice"))
                DigitsField(label: tr("devices.reprintPriceOverride"), text: $reprint, unit: "Rp", prompt: tr("devices.followDefault"))
            }
            Section {
                Toggle(tr("devices.operatingHours"), isOn: $hours)
                if hours {
                    DatePicker(tr("devices.openTime"), selection: $open, displayedComponents: .hourAndMinute)
                    DatePicker(tr("devices.closeTime"), selection: $close, displayedComponents: .hourAndMinute)
                }
            }
            .environment(\.timeZone, Date.wibZone)
        }
    }

    private func save() {
        var body: JSONObject = [
            "deviceName": .string(name.trimmed), "paperCapacity": JSONValue(Int(capacity)),
            "maintenanceMessage": JSONValue(message.orNil), "priceOverrideIdr": JSONValue(Int(price)),
            "reprintPriceOverrideIdr": JSONValue(Int(reprint)), "operatingHoursEnabled": .bool(hours),
        ]
        if hours {
            body["openTime"] = .string(open.wibTime)
            body["closeTime"] = .string(close.wibTime)
        }
        app.update(device, body, "settingsSaved") { dismiss() }
    }
}

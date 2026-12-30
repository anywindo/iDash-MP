import SwiftUI

struct RefillSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let device: Device
    @State private var capacity: String

    init(device: Device) {
        self.device = device
        _capacity = State(initialValue: device.paperCapacity > 0 ? "\(device.paperCapacity)" : "300")
    }

    var body: some View {
        FormSheet(title: tr("devices.refillTitle"), confirm: tr("devices.refillAndReset"), enabled: (Int(capacity) ?? 0) > 0, height: 320, action: refill) {
            Text("\(tr("devices.refillDescBefore")) \(device.name) \(tr("devices.refillDescAfter"))")
            Section {
                HStack {
                    ForEach([100, 300, 700], id: \.self) { n in
                        Button(tr("devices.sheetsPreset", ["count": n])) { capacity = "\(n)" }
                    }
                }
                DigitsField(label: tr("devices.rollCapacity"), text: $capacity)
            }
        }
    }

    private func refill() {
        let n = Int(capacity) ?? 0
        app.update(device, ["paperCapacity": JSONValue(n), "printCount": 0], "refillSuccess", count: n) { dismiss() }
    }
}

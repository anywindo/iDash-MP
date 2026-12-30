import SwiftUI

struct DeviceChecklist: View {
    let devices: [Option]
    @Binding var selected: [String]
    let empty: String
    var body: some View {
        if devices.isEmpty { Hint(empty) }
        ForEach(devices) { device in
            Toggle(device.label, isOn: $selected[contains: device.id]).toggleStyle(.checkbox)
        }
    }
}

extension Array where Element == String {
    subscript(contains id: String) -> Bool {
        get { contains(id) }
        set { if newValue { if !contains(id) { append(id) } } else { removeAll { $0 == id } } }
    }
}

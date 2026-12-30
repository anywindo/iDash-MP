import SwiftUI

struct DeviceCard: View {
    let device: Device
    var body: some View {
        NavigationLink(value: DeviceRoute(id: device.id)) {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    Dot(online: device.online)
                    Text(device.name).font(.headline).lineLimit(1)
                    Spacer()
                    Text(device.lastSeen).font(.callout).foregroundStyle(.secondary)
                }
                FlowLayout { ForEach(device.badges, id: \.text) { Pill($0) } }
                HStack(spacing: 6) {
                    Dot(device.camera.tone)
                    Text("\(tr("devices.camera")): \(device.camera.text)")
                    Dot(device.printer.tone).padding(.leading, 8)
                    Text("\(tr("devices.printer")): \(device.printer.text)")
                }
                .font(.callout).foregroundStyle(.secondary).lineLimit(1)
                Spacer(minLength: 0)
                PaperLevel(device: device)
            }
            .padding(16)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .background(.quinary, in: .rect(cornerRadius: 12))
            .contentShape(.rect(cornerRadius: 12))
        }
        .buttonStyle(.plain)
    }
}

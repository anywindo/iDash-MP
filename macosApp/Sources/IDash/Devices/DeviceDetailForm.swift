import SwiftUI

struct DeviceDetailForm: View {
    @Environment(AppModel.self) private var app
    let device: Device
    let commands: [CommandItem]
    @Binding var sheet: DeviceSheetKind?

    var body: some View {
        Form {
            Section {
                VStack(alignment: .leading, spacing: 10) {
                    FlowLayout { ForEach(device.badges, id: \.text) { Pill($0) } }
                    HStack {
                        Text(device.deviceId).monospaced().textSelection(.enabled)
                        Button(tr("devices.copyDeviceIdAria", ["name": device.name]), systemImage: "doc.on.doc", action: copyID)
                            .labelStyle(.iconOnly).buttonStyle(.borderless)
                    }
                    Hint("\(tr("devices.lastActive")) \(device.lastSeen)")
                    if !device.meta.isEmpty { Hint(device.meta) }
                }
                .padding(.vertical, 4)
            }
            HardwareSection(device: device, sheet: $sheet)
            RemoteSection(device: device, commands: commands, sheet: $sheet)
            Section(tr("overview.recentCommands")) {
                if commands.isEmpty { Hint(tr("overview.noCommands")) }
                ForEach(commands) { CommandRow(command: $0).padding(.vertical, 2) }
            }
            Section {
                Button(tr("devices.unbind"), role: .destructive) { sheet = .unbind }.foregroundStyle(.red)
            }
        }
        .formStyle(.grouped)
        .toolbar {
            ToolbarItem {
                Button(tr("devices.edit"), systemImage: "pencil") { sheet = .edit }.help(tr("devices.editTitle"))
            }
        }
    }

    private func copyID() { app.copy(device.deviceId, tr("devices.deviceIdCopied")) }
}

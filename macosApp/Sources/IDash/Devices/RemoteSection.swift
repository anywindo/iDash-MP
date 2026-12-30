import SwiftUI

struct RemoteSection: View {
    @Environment(AppModel.self) private var app
    let device: Device
    let commands: [CommandItem]
    @Binding var sheet: DeviceSheetKind?
    @State private var draft = ""

    private var kioskPending: Bool { commands.contains(where: \.kioskToggle) }

    var body: some View {
        let pending = Set(commands.filter(\.pending).map(\.type))
        Section(tr("devices.remoteControls")) {
            ActionToggle(label: tr("devices.maintenanceAria"), isOn: device.maintenance) { on in
                app.update(device, ["maintenanceMode": .bool(on)], on ? "maintenanceOn" : "maintenanceOff")
            }
            if device.maintenance || !device.maintenanceMessage.isEmpty {
                HStack {
                    TextRow(label: tr("devices.maintMessage"), text: $draft, prompt: tr("devices.maintPlaceholder"), limit: 240)
                        .onSubmit(saveMessage)
                    if draft != device.maintenanceMessage { Button(tr("common.save"), action: saveMessage) }
                }
                .onChange(of: device.maintenanceMessage, initial: true) { draft = device.maintenanceMessage }
            }
            ActionToggle(label: tr("devices.freeEventAria"), isOn: device.freeEvent) { on in
                app.update(device, ["operationMode": on ? "free_event" : "paid"], on ? "freeEventOn" : "freeEventOff")
            }
            VStack(alignment: .leading, spacing: 12) {
                Button(tr(kioskPending ? "devices.waitingKiosk" : device.kioskActive ? "devices.cmdExitKioskMode" : "devices.cmdEnterKioskMode"),
                       systemImage: "hand.tap", action: toggleKiosk)
                    .buttonStyle(.borderedProminent)
                    .disabled(kioskPending)
                FlowLayout(spacing: 8) {
                    ForEach(app.config.remoteCommands.filter { $0.type != "reset_to_idle" || device.kioskActive }) { spec in
                        let waiting = pending.contains(spec.type)
                        let name = tr("overview.cmd.\(spec.type)")
                        Button(waiting ? "\(name) · \(tr("devices.waiting"))" : name) { sheet = .command(spec) }
                            .disabled(waiting)
                    }
                }
            }
            .padding(.vertical, 6)
        }
        .disabled(app.busy)
    }

    private func saveMessage() {
        guard draft != device.maintenanceMessage else { return }
        app.update(device, ["maintenanceMessage": JSONValue(draft.orNil)], "maintUpdated")
    }

    private func toggleKiosk() {
        let enable = !device.kioskActive
        let word = enable ? "Enter" : "Exit"
        app.confirm(tr("devices.confirm\(word)KioskTitle"), tr("devices.confirm\(word)KioskDesc", ["name": device.name]), action: tr("devices.confirmContinue")) { [app, device] in
            app.command(device, "update_hardware_settings", ["kioskOptions": ["kioskActive": .bool(enable)]])
        }
    }
}

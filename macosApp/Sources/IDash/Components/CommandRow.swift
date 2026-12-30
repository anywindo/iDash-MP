import SwiftUI

struct CommandRow: View {
    @Environment(AppModel.self) private var app
    let command: CommandItem
    var cancellable = true

    var body: some View {
        InfoRow(command.label, command.details, symbol: "terminal") {
            if cancellable && command.pending {
                Button(tr("devices.cancel"), action: cancel).disabled(app.busy)
            }
            Pill(command.badge)
        }
    }

    private func cancel() { app.request("cancelCommand", ["id": .string(command.id)]) }
}

import SwiftUI

struct CommandSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let device: Device
    let spec: RemoteCommandSpec
    @State private var count = 1
    @State private var note = ""
    @State private var password = ""

    private var logout: Bool { spec.type == "force_logout" }
    private var free: Bool { spec.type == "grant_free_session" }

    var body: some View {
        FormSheet(title: tr("devices.\(spec.title)"), confirm: tr("devices.confirmContinue"), enabled: !logout || !password.isEmpty,
                  destructive: logout, height: free ? 340 : logout ? 320 : 220, action: send) {
            Text(tr("devices.\(spec.desc)", ["name": device.name]))
            if free {
                Section {
                    Picker(tr("devices.sessionCount"), selection: $count) {
                        ForEach(1...10, id: \.self) { Text("\($0)").tag($0) }
                    }
                    TextRow(label: tr("devices.noteOptional"), text: $note, limit: 140)
                }
            }
            if logout { SecureRow(label: tr("devices.dashboardPassword"), text: $password, hint: tr("devices.passwordHint")) }
        }
    }

    private func send() {
        var payload: JSONObject = [:]
        if free {
            payload["count"] = JSONValue(count)
            if let note = note.orNil { payload["note"] = .string(note) }
        } else if spec.type == "unlock_settings" {
            payload["minutes"] = 5
        }
        app.command(device, spec.type, payload, password: logout ? password : nil) { dismiss() }
    }
}

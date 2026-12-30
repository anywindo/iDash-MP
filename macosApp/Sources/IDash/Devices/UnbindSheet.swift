import SwiftUI

struct UnbindSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let device: Device
    @State private var password = ""

    var body: some View {
        FormSheet(title: tr("devices.confirmUnbindTitle"), confirm: tr("devices.unbind"), enabled: !password.isEmpty, destructive: true, height: 340, action: unbind) {
            Text(tr("devices.confirmUnbindDesc", ["name": device.name]))
            SecureRow(label: tr("devices.dashboardPassword"), text: $password, hint: tr("devices.passwordHint"))
        }
    }

    private func unbind() {
        app.mutate("DELETE", "/api/devices/\(device.id)", ["password": .string(password)], tr("devices.unbindSuccess", ["name": device.name])) { [app] in
            dismiss()
            _ = app.path.popLast()
        }
    }
}

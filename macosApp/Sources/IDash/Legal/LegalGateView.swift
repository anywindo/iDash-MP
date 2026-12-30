import SwiftUI

struct LegalGateView: View {
    @Environment(AppModel.self) private var app
    @State private var age = false
    @State private var accepted = false

    var body: some View {
        AuthFrame {
            Text(tr("legal.acceptTitle")).font(.title.bold())
            Hint(tr("legal.acceptIntro"))
            LegalChecklist(age: $age, accepted: $accepted, ageLabel: tr("legal.ageConfirm"))
            Button(action: accept) { Text(tr("legal.acceptSubmit")).frame(maxWidth: .infinity) }
                .buttonStyle(.borderedProminent)
                .controlSize(.extraLarge)
                .disabled(!age || !accepted || app.busy)
            Button(tr("common.logout"), action: app.signOut).buttonStyle(.link).frame(maxWidth: .infinity)
        }
    }

    private func accept() {
        app.run(app.boot) { [app] in
            _ = try await app.call("acceptLegal")
            return nil
        }
    }
}

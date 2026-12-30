import SwiftUI

struct SaveButton: View {
    @Environment(AppModel.self) private var app
    let title: String
    var enabled = true
    let action: () -> Void
    var body: some View {
        Button(app.busy ? tr("common.processing") : title, action: action)
            .buttonStyle(.borderedProminent)
            .disabled(!enabled || app.busy)
    }
}

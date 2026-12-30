import SwiftUI

struct FormSheet<Content: View>: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let title: String
    let confirm: String
    var enabled = true
    var destructive = false
    var height: CGFloat = 360
    let action: () -> Void
    @ContentBuilder var content: Content

    var body: some View {
        VStack(spacing: 0) {
            Text(title).font(.headline).frame(maxWidth: .infinity, alignment: .leading).padding([.horizontal, .top], 20)
            Form { content }
                .formStyle(.grouped)
                .scrollContentBackground(.hidden)
            FailureLine().padding(.horizontal, 20)
            HStack {
                if app.busy { ProgressView().controlSize(.small) }
                Spacer()
                Button(tr("common.cancel"), role: .cancel) { dismiss() }
                    .keyboardShortcut(.cancelAction)
                    .disabled(app.busy)
                Button(confirm, role: destructive ? .destructive : nil, action: action)
                    .keyboardShortcut(.defaultAction)
                    .buttonStyle(.borderedProminent)
                    .tint(destructive ? .red : .brand)
                    .disabled(!enabled || app.busy)
            }
            .padding(20)
        }
        .frame(width: 500, height: height)
    }
}

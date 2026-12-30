import SwiftUI

struct ToastView: View {
    @Environment(AppModel.self) private var app
    var body: some View {
        if let toast = app.toast {
            Button { app.toast = nil } label: {
                Label(toast.text, systemImage: toast.failed ? "exclamationmark.circle.fill" : "checkmark.circle.fill")
                    .symbolRenderingMode(.multicolor)
                    .multilineTextAlignment(.leading)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .glassEffect(.regular, in: .rect(cornerRadius: 18))
            }
            .buttonStyle(.plain)
            .frame(maxWidth: 560)
            .padding(.bottom, 64)
            .transition(.move(edge: .bottom).combined(with: .opacity))
            .onAppear { AccessibilityNotification.Announcement(toast.text).post() }
            .id(toast.id)
        }
    }
}

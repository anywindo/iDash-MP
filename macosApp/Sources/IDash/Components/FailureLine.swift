import SwiftUI

/// Sheets cover the toast overlay, so failures are repeated inline.
struct FailureLine: View {
    @Environment(AppModel.self) private var app
    @State private var initial: UUID?
    var body: some View {
        ZStack {
            Color.clear.frame(height: 0)
            if let toast = app.toast, toast.failed, toast.id != initial {
                Label(toast.text, systemImage: "exclamationmark.circle.fill")
                    .foregroundStyle(.red)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .onAppear { initial = app.toast?.id }
    }
}

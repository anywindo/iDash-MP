import SwiftUI

struct ErrorView: View {
    let message: String
    let retry: () -> Void
    var body: some View {
        ContentUnavailableView {
            Label(tr("error.title"), systemImage: "exclamationmark.triangle")
        } description: {
            Text(message)
        } actions: {
            Button(tr("common.retry"), action: retry)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

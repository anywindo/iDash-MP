import SwiftUI

struct LegalSheet: View {
    @Environment(\.dismiss) private var dismiss
    let slug: String


    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(tr("legal.header")).font(.headline)
                Spacer()
                Button(tr("common.close")) { dismiss() }.keyboardShortcut(.cancelAction)
            }
            .padding(14)
            Divider()
            LegalBrowser(initial: slug)
        }
        .frame(width: 820, height: 580)
    }
}

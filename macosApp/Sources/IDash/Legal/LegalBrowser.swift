import SwiftUI

struct LegalBrowser: View {
    @Environment(AppModel.self) private var app
    @State private var selection: String?

    init(initial: String = "terms") { _selection = State(initialValue: initial) }

    var body: some View {
        HStack(spacing: 0) {
            List(app.config.legalDocs, id: \.self, selection: $selection) { doc in
                Text(tr("legal.docs.\(doc).title"))
            }
            .frame(width: 220)
            Divider()
            LegalDocumentView(slug: selection ?? "terms").frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }
}

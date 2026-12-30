import SwiftUI

struct LegalChecklist: View {
    @Environment(AppModel.self) private var app
    @Binding var age: Bool
    @Binding var accepted: Bool
    let ageLabel: String
    @State private var open: LegalLink?

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            GroupBox {
                VStack(alignment: .leading, spacing: 8) {
                    ForEach(app.config.legalDocs, id: \.self) { doc in
                        Button { open = LegalLink(id: doc) } label: {
                            InfoRow(tr("legal.docs.\(doc).title"), tr("legal.docs.\(doc).summary"), symbol: "doc.text") {
                                Image(systemName: "arrow.up.right").foregroundStyle(.secondary)
                            }
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(6)
            }
            Toggle(ageLabel, isOn: $age).toggleStyle(.checkbox)
            Toggle(tr("legal.acceptAll"), isOn: $accepted).toggleStyle(.checkbox)
        }
        .sheet(item: $open) { LegalSheet(slug: $0.id) }
    }
}

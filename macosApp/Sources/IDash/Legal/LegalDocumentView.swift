import SwiftUI

struct LegalDocumentView: View {
    @Environment(AppModel.self) private var app
    let slug: String

    var body: some View {
        if let doc = LegalDocument.all(app.language)[slug] {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    VStack(alignment: .leading, spacing: 8) {
                        Pill(tr("legal.version", ["version": app.config.legalVersion]), .accent)
                        Text(doc.title).font(.largeTitle.bold())
                        Hint(doc.description)
                    }
                    ForEach(doc.sections) { section in
                        VStack(alignment: .leading, spacing: 8) {
                            Text(section.heading).font(.headline)
                            ForEach(section.paragraphs ?? [], id: \.self) { Text($0) }
                            ForEach(section.bullets ?? [], id: \.self) { bullet in
                                HStack(alignment: .firstTextBaseline) { Text("•"); Text(bullet) }.padding(.leading, 8)
                            }
                        }
                    }
                }
                .textSelection(.enabled)
                .frame(maxWidth: 720, alignment: .leading)
                .padding(28)
                .frame(maxWidth: .infinity)
            }
            .id(slug)
        }
    }
}

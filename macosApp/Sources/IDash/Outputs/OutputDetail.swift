import SwiftUI

struct OutputDetail: View {
    @Environment(AppModel.self) private var app
    let output: PhotoOutput

    var body: some View {
        Form {
            if output.active {
                Section {
                    OutputImage(output: output, maxDim: 1200).frame(height: 280).clipShape(.rect(cornerRadius: 8))
                    if let url = URL(string: output.shareUrl), !output.shareUrl.isEmpty {
                        HStack {
                            Button(tr("mobile.open"), action: { Desktop.open(output.shareUrl) }).buttonStyle(.borderedProminent)
                            Button(tr("outputs.copyLink")) { app.copy(output.shareUrl, tr("outputs.copySuccess")) }
                            Spacer()
                            ShareLink(item: url) { Label(tr("mobile.share"), systemImage: "square.and.arrow.up") }.labelStyle(.iconOnly)
                        }
                    }
                }
                if !output.photos.isEmpty {
                    Section {
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 70))]) {
                            ForEach(output.links.filter { output.photos.contains($0.url) }) { link in
                                Button { Desktop.open(link.url) } label: {
                                    SourceImage(src: link.url, fill: true, label: link.label, maxDim: 240).frame(height: 60).clipShape(.rect(cornerRadius: 6))
                                }
                                .buttonStyle(.plain).help(link.label)
                            }
                        }
                    }
                }
                Section {
                    FlowLayout {
                        ForEach(output.links) { link in Button(link.label) { Desktop.open(link.url) }.controlSize(.small) }
                    }
                }
            }
            Section(output.name) {
                LabeledContent(tr("outputs.sessionId"), value: output.sessionId)
                LabeledContent(tr("outputs.device"), value: output.device)
                LabeledContent(tr("outputs.created"), value: output.created)
                LabeledContent(tr("outputs.totalSizeLabel"), value: output.size)
            }
            .textSelection(.enabled)
            Button(tr("outputs.deletePermanent"), role: .destructive, action: remove).foregroundStyle(.red)
        }
        .formStyle(.grouped)
    }

    private func remove() {
        app.confirm(tr("outputs.deleteTitle"), "\(tr("outputs.deleteDescBefore")) \(output.sessionId) \(tr("outputs.deleteDescAfter"))",
                    action: tr("outputs.deleteShort"), destructive: true) { [app, output] in
            app.run {
                let res = try await app.api("DELETE", "/api/tenant/shared-outputs/\(output.id)")
                return tr("outputs.deleteSuccess", ["count": res.int("deletedObjectsCount")])
            }
        }
    }
}

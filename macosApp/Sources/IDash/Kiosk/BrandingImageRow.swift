import SwiftUI

struct BrandingImageRow: View {
    @Environment(AppModel.self) private var app
    let model: KioskModel
    let key: String
    let label: String
    let alt: String
    var background = false

    var body: some View {
        let src = model.value.str(key)
        LabeledContent(tr("kioskBranding.\(label)")) {
            HStack {
                if !src.isEmpty {
                    SourceImage(src: src, label: tr("kioskBranding.\(alt)"), maxDim: 200)
                        .frame(width: 48, height: 48)
                        .background(.quaternary)
                        .clipShape(.rect(cornerRadius: 6))
                    Button(tr("kioskShared.remove")) { model.value[text: key] = "" }
                }
                Button(tr(background ? "kioskBranding.uploadImage" : "kioskBranding.uploadLogo"), action: upload)
            }
        }
    }

    private func upload() {
        Task {
            guard let url = await Desktop.pickImage() else { return }
            let target = model.selection
            do {
                let data = try await Self.encode(url, background)
                if data.count > 340_000 { app.notify(tr("kioskBranding.imageTooLarge"), failed: true) }
                else if model.selection == target { model.value[text: key] = data }
            } catch {
                app.notify(tr("kioskBranding.unsupportedImage"), failed: true)
            }
        }
    }

    @concurrent private nonisolated static func encode(_ url: URL, _ background: Bool) async throws -> String {
        try Bitmap.branding(Data(contentsOf: url), background: background)
    }
}

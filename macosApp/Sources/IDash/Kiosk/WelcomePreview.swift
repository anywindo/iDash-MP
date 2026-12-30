import SwiftUI

struct WelcomePreview: View {
    @Environment(\.dismiss) private var dismiss
    let settings: JSONObject

    var body: some View {
        let ink = RGBA.parse(settings.str("welcomeTextColor"), fallback: .white).color
        VStack(alignment: .leading, spacing: 12) {
            Text(tr("kioskBranding.previewTitle")).font(.headline)
            Hint(tr("kioskBranding.previewDesc"))
            ZStack {
                RGBA.parse(settings.str("welcomeBackgroundColor"), fallback: RGBA(argb: 0xFF0F_172A)).color
                if settings.str("welcomeBackgroundType") == "image" {
                    SourceImage(src: settings.str("welcomeBackgroundImage"), fill: true)
                    Color.black.opacity(min(1, max(0, settings.num("welcomeOverlayOpacity", 0.45))))
                }
                VStack(spacing: 14) {
                    if !settings.str("welcomeLogoUrl").isEmpty {
                        SourceImage(src: settings.str("welcomeLogoUrl"), label: tr("kioskBranding.welcomeLogoPreviewAlt")).frame(width: 90, height: 90)
                    }
                    Text(settings.str("welcomeTitle").orNil ?? "Welcome to iBooth").font(.largeTitle.weight(.heavy)).foregroundStyle(ink)
                    Text(settings.str("welcomeSubtitle").orNil ?? "Tap anywhere to start your photo session").font(.title3).foregroundStyle(ink.opacity(0.85))
                    Text(settings.str("welcomeButtonText").orNil ?? "Start Photo Session")
                        .font(.title3.bold()).foregroundStyle(.white)
                        .padding(.horizontal, 26).padding(.vertical, 12)
                        .background(RGBA.parse(settings.str("welcomeAccentColor"), fallback: RGBA(argb: 0xFF6D_28D9)).color, in: .capsule)
                }
                .multilineTextAlignment(.center)
                .padding(30)
            }
            .frame(height: 400)
            .clipShape(.rect(cornerRadius: 12))
            HStack { Spacer(); Button(tr("kioskShared.close")) { dismiss() }.keyboardShortcut(.cancelAction) }
        }
        .padding(20)
        .frame(width: 680)
    }
}

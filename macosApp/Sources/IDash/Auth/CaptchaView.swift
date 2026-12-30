import SwiftUI
import WebKit

struct CaptchaView: View {
    @Environment(AppModel.self) private var app
    @Environment(\.colorScheme) private var scheme
    let model: CaptchaModel
    let round: Int

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let page = model.page {
                WebView(page)
                    .webViewContentBackground(.hidden)
                    .frame(height: 70)
            } else {
                Color.clear.frame(height: 70)
            }
            if let code = model.error {
                Text(tr("login.turnstileFailed", ["code": code])).font(.callout).foregroundStyle(.red)
                Button(tr("login.reloadCaptcha"), action: start)
            }
        }
        .onChange(of: "\(round)\(scheme)", initial: true, start)
        .onDisappear(perform: model.stop)
    }

    private func start() {
        model.start(siteKey: app.config.siteKey, origin: app.config.webUrl, dark: scheme == .dark, language: app.language)
    }
}

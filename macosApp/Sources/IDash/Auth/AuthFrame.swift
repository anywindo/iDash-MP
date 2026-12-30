import SwiftUI

struct AuthFrame<Content: View>: View {
    @ContentBuilder var content: Content

    private var headline: String {
        ["Lead", "Dashboard", "Mid", "Brand"].map { tr("login.brandHeadline\($0)") }.joined(separator: " ")
    }

    var body: some View {
        HStack(spacing: 0) {
            VStack(alignment: .leading) {
                BrandImage(name: "logo_dark").frame(height: 30)
                Spacer()
                Text(headline).font(.system(size: 34, weight: .heavy)).foregroundStyle(.white)
            }
            .padding(48)
            .padding(.top, 20)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
            .background {
                SourceImage(src: "/mainsite_bg.jpg", fill: true, maxDim: 1600)
                    .overlay { LinearGradient(colors: [Color(red: 0.07, green: 0.02, blue: 0.16).opacity(0.6), Color(red: 0.1, green: 0.03, blue: 0.25).opacity(0.95)], startPoint: .top, endPoint: .bottom) }
            }
            .ignoresSafeArea()

            GeometryReader { proxy in
            ScrollView {
                VStack(alignment: .leading, spacing: 14) { content }
                    .frame(maxWidth: 400)
                    .padding(32)
                    .frame(maxWidth: .infinity)
                    .frame(minHeight: proxy.size.height)
            }
            .scrollBounceBehavior(.basedOnSize)
            }
            .frame(maxWidth: .infinity)
        }
        .toolbar(removing: .title)
        .toolbarBackgroundVisibility(.hidden, for: .windowToolbar)
    }
}

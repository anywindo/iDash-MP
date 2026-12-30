import SwiftUI

struct RootView: View {
    @Environment(AppModel.self) private var app

    var body: some View {
        @Bindable var app = app
        Group {
            switch app.phase {
            case .loading: ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
            case .signedOut: LoginView(email: app.rememberedEmail)
            case .needsLegal: LegalGateView()
            case .failed(let message):
                ContentUnavailableView {
                    Label(tr("error.title"), systemImage: "exclamationmark.triangle")
                } description: {
                    Text(message)
                } actions: {
                    Button(tr("common.retry"), action: app.boot).buttonStyle(.borderedProminent)
                    Button(tr("common.logout"), action: app.signOut)
                }
            case .ready:
                if let editor = app.editor {
                    EditorView().environment(editor).id(ObjectIdentifier(editor))
                } else {
                    DashboardView().id(app.tenant.id)
                }
            }
        }
        .tint(.brand)
        .environment(\.locale, Localizer.shared.locale)
        .overlay(alignment: .bottom) { ToastView() }
        .animation(.snappy, value: app.toast)
        .alert(app.confirmation?.title ?? "", item: $app.confirmation) { item in
            Button(item.action, role: item.destructive ? .destructive : nil, action: item.perform)
            Button(tr("common.cancel"), role: .cancel) {}
        } message: { item in
            Text(item.message)
        }
    }
}

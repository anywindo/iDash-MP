import SwiftUI

struct LoginView: View {
    @Environment(AppModel.self) private var app
    @State private var model: AuthModel

    init(email: String) { _model = State(initialValue: AuthModel(email: email)) }

    var body: some View {
        @Bindable var model = model
        AuthFrame {
            HStack {
                Spacer()
                Button(app.language == "id" ? "English" : "Bahasa Indonesia") { app.language = app.language == "id" ? "en" : "id" }
                    .buttonStyle(.link)
            }
            VStack(alignment: .leading, spacing: 6) {
                Text(tr(model.mode.heading.0)).font(.title.bold())
                Hint(tr(model.mode.heading.1))
            }
            if !app.config.configured { Text(tr("mobile.missingConfig")).foregroundStyle(.red) }
            if model.mode == .login || model.mode == .register {
                Picker(tr("login.tabLogin"), selection: $model.tab) {
                    Text(tr("login.tabLogin")).tag(AuthMode.login)
                    Text(tr("login.tabRegister")).tag(AuthMode.register)
                }
                .pickerStyle(.segmented)
                .labelsHidden()
                .fixedSize()
            }
            if let info = model.info { Label(info, systemImage: "checkmark.circle").foregroundStyle(.green) }
            LoginFields(model: model)
            if model.mode == .register {
                LegalChecklist(age: $model.age, accepted: $model.accepted, ageLabel: tr("login.ageConfirm"))
            }
            if model.needsCaptcha(app) { CaptchaView(model: model.captcha, round: model.round) }
            if let error = model.error { Text(error).foregroundStyle(.red).fixedSize(horizontal: false, vertical: true) }
            Button(action: submit) {
                Text(tr(model.loading ? "common.processing" : model.mode.submit)).frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.extraLarge)
            .keyboardShortcut(.defaultAction)
            .disabled(!model.ready || !app.config.configured)
            VStack(spacing: 10) {
                switch model.mode {
                case .login:
                    Button(tr("login.forgotPassword")) { model.switchTo(.forgot) }.buttonStyle(.link)
                    Text(tr("login.iboothAccountNotice")).font(.caption).foregroundStyle(.secondary).multilineTextAlignment(.center)
                case .forgot:
                    Button(tr("mobile.haveRecovery")) { model.switchTo(.recover) }.buttonStyle(.link)
                    Button(tr("login.backToLogin")) { model.switchTo(.login) }.buttonStyle(.link)
                case .recover:
                    Button(tr("reset.backToLogin")) { model.switchTo(.login) }.buttonStyle(.link)
                case .register: EmptyView()
                }
            }
            .frame(maxWidth: .infinity)
        }
    }

    private func submit() { model.submit(app) }
}
